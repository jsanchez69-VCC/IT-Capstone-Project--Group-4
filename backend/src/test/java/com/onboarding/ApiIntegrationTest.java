package com.onboarding;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * Runs the whole backend (security, controllers, services, database) against a fresh in-memory H2 database
 * and calls the REST API the way the frontend does. The four demo accounts are created on startup.
 *
 * Every test makes its own employees with unique emails, so the tests do not depend on each other.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:apitest;DB_CLOSE_DELAY=-1",
        "spring.jpa.show-sql=false",
        "app.seed-demo-data=true",
        "app.security.enforce=true"
})
@AutoConfigureMockMvc
class ApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private String admin;
    private String it;
    private String hr;
    private String employee;

    @BeforeEach
    void logIn() throws Exception {
        admin = login("admin", "Admin123!");
        it = login("it", "It123456!");
        hr = login("hr", "Hr123456!");
        employee = login("employee", "Employee123!");
    }

    // ---------------------------------------------------------------- helpers

    /** Small wrapper around a response: status code, body, and a JSON lookup. */
    private record Response(int status, String body, MvcResult result) {
        <T> T json(String path) {
            return JsonPath.read(body, path);
        }

        long id() {
            return ((Number) json("$.id")).longValue();
        }

        String header(String name) {
            return result.getResponse().getHeader(name);
        }
    }

    private Response call(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        MvcResult result = mvc.perform(request).andReturn();
        return new Response(result.getResponse().getStatus(), result.getResponse().getContentAsString(), result);
    }

    private String login(String username, String password) throws Exception {
        Response r = call(post("/api/auth/login"), null,
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
        assertEquals(200, r.status(), "login failed for " + username + ": " + r.body());
        return r.json("$.token");
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private long createEmployee(String name, String email) throws Exception {
        Response r = call(post("/api/employees"), hr, """
                {"fullName":"%s","email":"%s","jobTitle":"Designer","department":"Creative"}
                """.formatted(name, email));
        assertEquals(200, r.status(), r.body());
        return r.id();
    }

    private long createEmployee() throws Exception {
        String u = unique();
        return createEmployee("Test " + u, u + "@example.com");
    }

    private long createEquipment(String condition) throws Exception {
        String extra = condition == null ? "" : ",\"condition\":\"" + condition + "\"";
        Response r = call(post("/api/equipment"), it,
                "{\"type\":\"Laptop\",\"serialNumber\":\"SN-" + unique() + "\",\"model\":\"Dell 5440\"" + extra + "}");
        assertEquals(200, r.status(), r.body());
        return r.id();
    }

    private Response startProcess(long employeeId, String type) throws Exception {
        return call(post("/api/processes/start"), hr,
                "{\"employeeId\":" + employeeId + ",\"type\":\"" + type + "\"}");
    }

    private void setTask(long taskId, String status) throws Exception {
        Response r = call(patch("/api/processes/tasks/" + taskId), it, "{\"status\":\"" + status + "\"}");
        assertEquals(200, r.status(), r.body());
    }

    private List<Number> taskIds(Response process) {
        return process.json("$.tasks[*].id");
    }

    // ---------------------------------------------------------------- authentication

    @Test
    void wrongPasswordGets401WithoutSayingWhichFieldWasWrong() throws Exception {
        Response wrongPassword = call(post("/api/auth/login"), null, "{\"username\":\"admin\",\"password\":\"nope1234\"}");
        Response wrongUser = call(post("/api/auth/login"), null, "{\"username\":\"nobody\",\"password\":\"nope1234\"}");
        assertEquals(401, wrongPassword.status());
        assertEquals(wrongPassword.body(), wrongUser.body());
    }

    @Test
    void meReturnsTheLoggedInUser() throws Exception {
        Response r = call(get("/api/auth/me"), hr, null);
        assertEquals(200, r.status());
        assertEquals("hr", r.json("$.username"));
        assertEquals("HR", r.json("$.role"));
        assertFalse(r.body().contains("password"), "the password hash must never be returned");
    }

    @Test
    void noTokenGets401() throws Exception {
        assertEquals(401, call(get("/api/employees"), null, null).status());
    }

    @Test
    void logoutEndsTheToken() throws Exception {
        String token = login("it", "It123456!");
        assertEquals(200, call(get("/api/auth/me"), token, null).status());
        call(post("/api/auth/logout"), token, null);
        assertEquals(401, call(get("/api/auth/me"), token, null).status());
    }

    @Test
    void onlyAdminCanRegisterAndDuplicatesAreRejected() throws Exception {
        String u = unique();
        String body = "{\"username\":\"user" + u + "\",\"email\":\"user" + u + "@example.com\","
                + "\"password\":\"Password1!\",\"role\":\"EMPLOYEE\"}";
        assertEquals(403, call(post("/api/auth/register"), hr, body).status());
        assertEquals(200, call(post("/api/auth/register"), admin, body).status());
        assertTrue(call(post("/api/auth/register"), admin, body).status() >= 400, "duplicate username must fail");
        login("user" + u, "Password1!");
    }

    @Test
    void shortPasswordIsRejected() throws Exception {
        String u = unique();
        Response r = call(post("/api/auth/register"), admin,
                "{\"username\":\"s" + u + "\",\"email\":\"s" + u + "@example.com\",\"password\":\"abc\",\"role\":\"EMPLOYEE\"}");
        assertEquals(400, r.status());
    }

    // ---------------------------------------------------------------- passwords and account disabling

    /** Creates a login account and returns its id. */
    private long createAccount(String username, String email, String password, String role) throws Exception {
        Response r = call(post("/api/auth/register"), admin, """
                {"username":"%s","email":"%s","password":"%s","role":"%s"}
                """.formatted(username, email, password, role));
        assertEquals(200, r.status(), r.body());
        return r.id();
    }

    private int loginStatus(String username, String password) throws Exception {
        return call(post("/api/auth/login"), null,
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}").status();
    }

    @Test
    void changingMyPasswordKeepsThisLoginAndEndsTheOthers() throws Exception {
        String u = "pw" + unique();
        createAccount(u, u + "@example.com", "OldPassword1!", "EMPLOYEE");
        String thisBrowser = login(u, "OldPassword1!");
        String otherBrowser = login(u, "OldPassword1!");

        assertEquals(400, call(put("/api/auth/password"), thisBrowser,
                "{\"currentPassword\":\"wrong-one\",\"newPassword\":\"NewPassword1!\"}").status(), "wrong current password");
        assertEquals(400, call(put("/api/auth/password"), thisBrowser,
                "{\"currentPassword\":\"OldPassword1!\",\"newPassword\":\"short\"}").status(), "too short");
        assertEquals(400, call(put("/api/auth/password"), thisBrowser,
                "{\"currentPassword\":\"OldPassword1!\",\"newPassword\":\"OldPassword1!\"}").status(), "same as before");
        assertEquals(401, call(put("/api/auth/password"), null,
                "{\"currentPassword\":\"OldPassword1!\",\"newPassword\":\"NewPassword1!\"}").status(), "needs a login");

        Response changed = call(put("/api/auth/password"), thisBrowser,
                "{\"currentPassword\":\"OldPassword1!\",\"newPassword\":\"NewPassword1!\"}");
        assertEquals(200, changed.status(), changed.body());

        assertEquals(200, call(get("/api/auth/me"), thisBrowser, null).status(), "this login keeps working");
        assertEquals(401, call(get("/api/auth/me"), otherBrowser, null).status(), "other logins are ended");
        assertEquals(401, loginStatus(u, "OldPassword1!"));
        assertEquals(200, loginStatus(u, "NewPassword1!"));
    }

    @Test
    void adminCanResetAPassword() throws Exception {
        String u = "reset" + unique();
        long id = createAccount(u, u + "@example.com", "Forgotten1!", "IT");
        String token = login(u, "Forgotten1!");
        String body = "{\"newPassword\":\"Temporary1!\"}";

        assertEquals(403, call(post("/api/users/" + id + "/reset-password"), hr, body).status());
        assertEquals(400, call(post("/api/users/" + id + "/reset-password"), admin, "{\"newPassword\":\"short\"}").status());
        assertEquals(200, call(post("/api/users/" + id + "/reset-password"), admin, body).status());

        assertEquals(401, call(get("/api/auth/me"), token, null).status(), "logged out everywhere");
        assertEquals(401, loginStatus(u, "Forgotten1!"));
        assertEquals(200, loginStatus(u, "Temporary1!"));
    }

    @Test
    void adminCanDisableAndEnableAnAccount() throws Exception {
        String u = "dis" + unique();
        long id = createAccount(u, u + "@example.com", "Password1!", "HR");
        String token = login(u, "Password1!");

        assertEquals(403, call(post("/api/users/" + id + "/disable"), hr, null).status());
        Response disabled = call(post("/api/users/" + id + "/disable"), admin, null);
        assertEquals(200, disabled.status(), disabled.body());
        assertEquals(false, disabled.json("$.enabled"));
        assertNotNull(disabled.json("$.disabledAt"));

        assertEquals(401, call(get("/api/auth/me"), token, null).status(), "logged out immediately");
        Response refused = call(post("/api/auth/login"), null, "{\"username\":\"" + u + "\",\"password\":\"Password1!\"}");
        assertEquals(401, refused.status());
        assertTrue(refused.body().contains("disabled"), refused.body());
        assertEquals(401, loginStatus(u, "wrong-password"), "wrong password still just says invalid");

        Response enabled = call(post("/api/users/" + id + "/enable"), admin, null);
        assertEquals(true, enabled.json("$.enabled"));
        assertEquals(200, loginStatus(u, "Password1!"));
    }

    @Test
    void adminCannotDisableTheirOwnAccount() throws Exception {
        long adminId = ((Number) call(get("/api/auth/me"), admin, null).json("$.id")).longValue();
        assertEquals(409, call(post("/api/users/" + adminId + "/disable"), admin, null).status());
        assertEquals(200, call(get("/api/auth/me"), admin, null).status());
    }

    @Test
    void onlyAdminCanListAccountsAndPasswordsAreNeverShown() throws Exception {
        assertEquals(403, call(get("/api/users"), it, null).status());
        Response users = call(get("/api/users"), admin, null);
        assertEquals(200, users.status());
        assertFalse(users.body().contains("passwordHash"));
        assertTrue(users.body().contains("\"enabled\""));
    }

    @Test
    void removingSystemAccessDuringOffboardingDisablesTheirLogin() throws Exception {
        String u = "leaver" + unique();
        createAccount(u, u + "@example.com", "Password1!", "EMPLOYEE");
        long employeeId = createEmployee("Leaver " + u, u + "@example.com"); // linked by email
        String token = login(u, "Password1!");

        Response process = startProcess(employeeId, "OFFBOARDING");
        List<Number> ids = taskIds(process);
        List<String> names = process.json("$.tasks[*].description");
        long removeAccess = ids.get(names.indexOf("Remove system access")).longValue();

        setTask(ids.get(0).longValue(), "DONE"); // an unrelated task does not disable anything
        assertEquals(200, call(get("/api/auth/me"), token, null).status());

        setTask(removeAccess, "DONE");
        assertEquals(401, call(get("/api/auth/me"), token, null).status(), "logged out immediately");
        assertEquals(401, loginStatus(u, "Password1!"));
        assertEquals(true, call(get("/api/employees/" + employeeId), hr, null).json("$.accessRemoved"));
        assertTrue(call(get("/api/notifications"), it, null).body().contains("Login account " + u + " was disabled"));
    }

    @Test
    void finishingACustomOffboardingAlsoDisablesTheLogin() throws Exception {
        String u = "custom" + unique();
        long userId = createAccount(u, "other-" + u + "@example.com", "Password1!", "EMPLOYEE");
        long employeeId = createEmployee("Custom " + u, u + "@example.com");
        call(post("/api/employees/" + employeeId + "/link-user"), admin, "{\"userId\":" + userId + "}"); // linked by hand

        Response process = call(post("/api/processes/start"), hr, "{\"employeeId\":" + employeeId
                + ",\"type\":\"OFFBOARDING\",\"taskDescriptions\":[\"Say goodbye\"]}");
        setTask(taskIds(process).get(0).longValue(), "DONE");
        assertEquals(401, loginStatus(u, "Password1!"));
    }

    @Test
    void offboardingNeverDisablesTheLastAdministrator() throws Exception {
        long employeeId = createEmployee("Admin Person", "admin@example.com"); // same email as the only admin account
        Response process = call(post("/api/processes/start"), hr, "{\"employeeId\":" + employeeId
                + ",\"type\":\"OFFBOARDING\",\"taskDescriptions\":[\"Hand over\"]}");
        setTask(taskIds(process).get(0).longValue(), "DONE");

        assertEquals(200, loginStatus("admin", "Admin123!"), "the only Administrator must still be able to log in");
        assertTrue(call(get("/api/notifications"), it, null).body().contains("NOT disabled"));
    }

    // ---------------------------------------------------------------- fixes for problems found in review

    @Test
    void emailsDifferingOnlyInCaseCountAsTheSame() throws Exception {
        String u = "Case" + unique();
        createEmployee("Case One", u + "@example.com");
        assertEquals(400, call(post("/api/employees"), hr, "{\"fullName\":\"Case Two\",\"email\":\""
                + u.toLowerCase() + "@example.com\",\"jobTitle\":\"A\",\"department\":\"B\"}").status());

        createAccount(u.toLowerCase(), u.toLowerCase() + "@example.com", "Password1!", "EMPLOYEE");
        assertEquals(400, call(post("/api/auth/register"), admin, "{\"username\":\"" + u.toUpperCase()
                + "\",\"email\":\"x" + u + "@example.com\",\"password\":\"Password1!\"}").status(), "username in other case");
        assertEquals(400, call(post("/api/auth/register"), admin, "{\"username\":\"other" + u
                + "\",\"email\":\"" + u.toUpperCase() + "@EXAMPLE.COM\",\"password\":\"Password1!\"}").status(), "email in other case");

        // the account (lower case email) still finds the employee (mixed case email)
        String token = login(u.toLowerCase(), "Password1!");
        assertEquals(200, call(get("/api/me/employee"), token, null).status());
    }

    @Test
    void changingAnEmployeeEmailToOneInUseIsRejectedClearly() throws Exception {
        String taken = "taken" + unique() + "@example.com";
        createEmployee("Has It", taken);
        long other = createEmployee();
        Response r = call(put("/api/employees/" + other), hr, "{\"fullName\":\"Other\",\"email\":\""
                + taken.toUpperCase() + "\",\"jobTitle\":\"A\",\"department\":\"B\"}");
        assertEquals(400, r.status());
        assertTrue(r.body().contains("already uses this email"), r.body());
    }

    @Test
    void blankCustomTasksGive400NotACrash() throws Exception {
        long employeeId = createEmployee();
        assertEquals(400, call(post("/api/processes/start"), hr, "{\"employeeId\":" + employeeId
                + ",\"type\":\"ONBOARDING\",\"taskDescriptions\":[\"Fine\",\"  \"]}").status());
        assertEquals(400, call(post("/api/processes/start"), hr, "{\"employeeId\":" + employeeId
                + ",\"type\":\"ONBOARDING\",\"taskDescriptions\":[null]}").status());
        assertEquals(200, startProcess(employeeId, "ONBOARDING").status(), "nothing was half-created");
    }

    @Test
    void registeringWithoutEmailGives400() throws Exception {
        Response r = call(post("/api/auth/register"), admin, "{\"username\":\"noemail" + unique() + "\",\"password\":\"Password1!\"}");
        assertEquals(400, r.status());
        assertTrue(r.body().contains("email"), r.body());
    }

    @Test
    void equipmentNeedsASerialNumber() throws Exception {
        assertEquals(400, call(post("/api/equipment"), it, "{\"type\":\"Laptop\"}").status());
        assertEquals(400, call(post("/api/equipment"), it, "{\"type\":\"Laptop\",\"serialNumber\":\"  \"}").status());
    }

    @Test
    void equipmentCannotBeIssuedToAnInactiveEmployee() throws Exception {
        String u = unique();
        long employeeId = createEmployee("Left " + u, u + "@example.com");
        call(put("/api/employees/" + employeeId), hr, """
                {"fullName":"Left %s","email":"%s@example.com","jobTitle":"A","department":"B","status":"INACTIVE"}
                """.formatted(u, u));
        long item = createEquipment(null);
        assertEquals(409, call(post("/api/equipment/issue"), it,
                "{\"equipmentId\":" + item + ",\"employeeId\":" + employeeId + "}").status());
    }

    @Test
    void anEmployeeCannotSubmitATicketInSomeoneElsesName() throws Exception {
        long someoneElse = createEmployee();
        Response r = call(post("/api/tickets"), employee, "{\"title\":\"Not me\",\"employeeId\":" + someoneElse + "}");
        assertEquals(200, r.status());
        Object createdBy = r.json("$.createdBy");
        assertTrue(createdBy == null || ((Number) r.json("$.createdBy.id")).longValue() != someoneElse);

        Response byStaff = call(post("/api/tickets"), hr, "{\"title\":\"For them\",\"employeeId\":" + someoneElse + "}");
        assertEquals(someoneElse, ((Number) byStaff.json("$.createdBy.id")).longValue(), "staff may file for someone");
    }

    // ---------------------------------------------------------------- role rules

    @Test
    void employeeRoleCannotUseStaffEndpoints() throws Exception {
        assertEquals(403, call(get("/api/employees"), employee, null).status());
        assertEquals(403, call(get("/api/dashboard/summary"), employee, null).status());
        assertEquals(403, call(get("/api/activity"), employee, null).status());
        assertEquals(403, call(post("/api/equipment"), employee,
                "{\"type\":\"Laptop\",\"serialNumber\":\"X-" + unique() + "\"}").status());
    }

    @Test
    void hrCannotManageEquipmentAndItCannotCreateEmployees() throws Exception {
        assertEquals(403, call(post("/api/equipment"), hr,
                "{\"type\":\"Laptop\",\"serialNumber\":\"X-" + unique() + "\"}").status());
        String u = unique();
        assertEquals(403, call(post("/api/employees"), it,
                "{\"fullName\":\"X\",\"email\":\"" + u + "@example.com\",\"jobTitle\":\"A\",\"department\":\"B\"}").status());
    }

    @Test
    void onlyAdminSeesTheActivityLog() throws Exception {
        createEmployee();
        assertEquals(403, call(get("/api/activity"), hr, null).status());
        Response r = call(get("/api/activity?limit=5"), admin, null);
        assertEquals(200, r.status());
        assertTrue(((List<?>) r.json("$")).size() <= 5);
    }

    // ---------------------------------------------------------------- employees

    @Test
    void employeeCrud() throws Exception {
        String u = unique();
        long id = createEmployee("Jane " + u, u + "@example.com");

        Response one = call(get("/api/employees/" + id), hr, null);
        assertEquals("ACTIVE", one.json("$.status"));
        assertEquals(false, one.json("$.accessRemoved"));

        Response updated = call(put("/api/employees/" + id), hr, """
                {"fullName":"Jane Updated","email":"%s@example.com","jobTitle":"Lead","department":"Creative"}
                """.formatted(u));
        assertEquals(200, updated.status(), updated.body());
        assertEquals("Lead", updated.json("$.jobTitle"));

        assertEquals(403, call(delete("/api/employees/" + id), hr, null).status());
        assertEquals(204, call(delete("/api/employees/" + id), admin, null).status());
        assertEquals(400, call(get("/api/employees/" + id), hr, null).status());
    }

    @Test
    void duplicateEmployeeEmailIsRejected() throws Exception {
        String email = unique() + "@example.com";
        createEmployee("First", email);
        Response r = call(post("/api/employees"), hr,
                "{\"fullName\":\"Second\",\"email\":\"" + email + "\",\"jobTitle\":\"A\",\"department\":\"B\"}");
        assertTrue(r.status() == 400 || r.status() == 409, "got " + r.status());
    }

    @Test
    void futureStartDateIsUpcomingAndSearchWorks() throws Exception {
        String u = unique();
        Response r = call(post("/api/employees"), hr, """
                {"fullName":"Future %s","email":"%s@example.com","jobTitle":"Dev","department":"IT","startDate":"2099-01-01"}
                """.formatted(u, u));
        assertEquals("UPCOMING", r.json("$.status"));

        Response search = call(get("/api/employees?search=Future " + u), hr, null);
        assertEquals(1, ((List<?>) search.json("$")).size());
    }

    @Test
    void employeeWithAProcessCannotBeDeleted() throws Exception {
        long id = createEmployee();
        startProcess(id, "ONBOARDING");
        assertEquals(409, call(delete("/api/employees/" + id), admin, null).status());
    }

    @Test
    void adminCanLinkAndUnlinkALoginAccount() throws Exception {
        long employeeId = createEmployee();
        String u = unique();
        Response user = call(post("/api/auth/register"), admin, "{\"username\":\"link" + u + "\",\"email\":\"other"
                + u + "@example.com\",\"password\":\"Password1!\",\"role\":\"EMPLOYEE\"}");
        String linkBody = "{\"userId\":" + user.id() + "}";

        assertEquals(403, call(post("/api/employees/" + employeeId + "/link-user"), hr, linkBody).status());
        assertEquals(200, call(post("/api/employees/" + employeeId + "/link-user"), admin, linkBody).status());

        String token = login("link" + u, "Password1!");
        assertEquals(employeeId, call(get("/api/me/employee"), token, null).id());

        assertEquals(200, call(delete("/api/employees/" + employeeId + "/link-user"), admin, null).status());
        assertEquals(400, call(get("/api/me/employee"), token, null).status());
    }

    // ---------------------------------------------------------------- processes and checklists

    @Test
    void onboardingGetsTheDefaultChecklistAndStatusFollowsTheTasks() throws Exception {
        long employeeId = createEmployee();
        Response process = call(post("/api/processes/start"), hr,
                "{\"employeeId\":" + employeeId + ",\"type\":\"ONBOARDING\",\"startDate\":\"2026-11-01\"}");
        assertEquals(200, process.status(), process.body());
        assertEquals(7, (int) process.json("$.totalTasks"));
        assertEquals("NOT_STARTED", process.json("$.status"));
        assertEquals("2026-11-01", call(get("/api/employees/" + employeeId), hr, null).json("$.startDate"));

        long processId = process.id();
        List<Number> tasks = taskIds(process);

        setTask(tasks.get(0).longValue(), "IN_PROGRESS");
        assertEquals("IN_PROGRESS", call(get("/api/processes/" + processId), hr, null).json("$.status"));

        for (Number task : tasks) {
            setTask(task.longValue(), "DONE");
        }
        Response done = call(get("/api/processes/" + processId), hr, null);
        assertEquals("COMPLETED", done.json("$.status"));
        assertEquals(100, (int) done.json("$.progressPercent"));
        assertNotNull(done.json("$.completedDate"));
    }

    @Test
    void customTaskListReplacesTheDefault() throws Exception {
        long employeeId = createEmployee();
        Response r = call(post("/api/processes/start"), hr, "{\"employeeId\":" + employeeId
                + ",\"type\":\"ONBOARDING\",\"taskDescriptions\":[\"Order badge\",\"Book desk\"]}");
        assertEquals(2, (int) r.json("$.totalTasks"));
        assertEquals("Order badge", r.json("$.tasks[0].description"));
    }

    @Test
    void processRulesAreEnforced() throws Exception {
        long employeeId = createEmployee();
        assertEquals(200, startProcess(employeeId, "ONBOARDING").status());
        assertEquals(409, startProcess(employeeId, "ONBOARDING").status(), "second unfinished onboarding");
        assertEquals(400, call(post("/api/processes/start"), hr, "{\"employeeId\":" + employeeId
                + ",\"type\":\"OFFBOARDING\",\"startDate\":\"2026-11-10\",\"endDate\":\"2026-11-01\"}").status(),
                "end before start");
        assertEquals(400, startProcess(999_999, "ONBOARDING").status(), "unknown employee");
        assertEquals(403, call(post("/api/processes/start"), it,
                "{\"employeeId\":" + employeeId + ",\"type\":\"OFFBOARDING\"}").status(), "IT cannot start processes");
    }

    @Test
    void badTaskStatusGets400() throws Exception {
        long employeeId = createEmployee();
        long task = taskIds(startProcess(employeeId, "ONBOARDING")).get(0).longValue();
        assertEquals(400, call(patch("/api/processes/tasks/" + task), it, "{\"status\":\"BOGUS\"}").status());
    }

    @Test
    void finishingOffboardingRemovesAccessReturnsEquipmentAndDeactivates() throws Exception {
        long employeeId = createEmployee();
        long laptop = createEquipment("NEW");
        assertEquals(200, call(post("/api/equipment/issue"), it,
                "{\"equipmentId\":" + laptop + ",\"employeeId\":" + employeeId + "}").status());

        Response process = startProcess(employeeId, "OFFBOARDING");
        assertEquals(6, (int) process.json("$.totalTasks"));
        for (Number task : taskIds(process)) {
            setTask(task.longValue(), "DONE");
        }

        Response person = call(get("/api/employees/" + employeeId), hr, null);
        assertEquals("INACTIVE", person.json("$.status"));
        assertEquals(true, person.json("$.accessRemoved"));
        assertNotNull(person.json("$.endDate"));
        assertEquals("AVAILABLE", call(get("/api/equipment"), it, null)
                .<List<String>>json("$[?(@.id == " + laptop + ")].status").get(0));

        assertEquals(409, startProcess(employeeId, "ONBOARDING").status(), "no new process for INACTIVE employee");
    }

    // ---------------------------------------------------------------- equipment

    @Test
    void equipmentIssueReturnAndRules() throws Exception {
        long employeeId = createEmployee();
        long item = createEquipment(null);
        String issue = "{\"equipmentId\":" + item + ",\"employeeId\":" + employeeId + "}";

        Response issued = call(post("/api/equipment/issue"), it, issue);
        assertEquals("ISSUED", issued.json("$.status"));
        assertEquals("GOOD", issued.json("$.condition"), "condition defaults to GOOD");
        assertNotNull(issued.json("$.issuedDate"));
        assertEquals(409, call(post("/api/equipment/issue"), it, issue).status(), "already issued");

        assertEquals(1, ((List<?>) call(get("/api/equipment/employee/" + employeeId), it, null).json("$")).size());
        assertEquals(200, call(post("/api/equipment/" + item + "/sign-receipt"), it, null).status());

        Response returned = call(post("/api/equipment/" + item + "/return"), it, "{\"condition\":\"DAMAGED\"}");
        assertEquals("LOST_OR_DAMAGED", returned.json("$.status"));
        assertNotNull(returned.json("$.returnedDate"));
        assertEquals(409, call(post("/api/equipment/" + item + "/return"), it, null).status(), "returned twice");
        assertEquals(409, call(post("/api/equipment/issue"), it, issue).status(), "damaged cannot be issued");

        Response repaired = call(patch("/api/equipment/" + item), it, "{\"condition\":\"FAIR\"}");
        assertEquals("AVAILABLE", repaired.json("$.status"));
    }

    @Test
    void duplicateSerialNumberGets409() throws Exception {
        String serial = "{\"type\":\"Laptop\",\"serialNumber\":\"DUP-" + unique() + "\"}";
        assertEquals(200, call(post("/api/equipment"), it, serial).status());
        assertEquals(409, call(post("/api/equipment"), it, serial).status());
    }

    @Test
    void equipmentHistoryRecordsAddIssueAndReturn() throws Exception {
        long employeeId = createEmployee();
        long item = createEquipment(null);
        call(post("/api/equipment/issue"), it, "{\"equipmentId\":" + item + ",\"employeeId\":" + employeeId + "}");
        call(post("/api/equipment/" + item + "/return"), it, null);

        assertEquals(List.of("ADDED", "ISSUED", "RETURNED"),
                List.copyOf(call(get("/api/equipment/" + item + "/history"), it, null).<List<String>>json("$[*].eventType"))
                        .stream().sorted((a, b) -> order(a) - order(b)).toList());
        assertEquals(2, ((List<?>) call(get("/api/equipment/history/employee/" + employeeId), hr, null).json("$")).size());
        assertEquals(403, call(get("/api/equipment/" + item + "/history"), employee, null).status());
    }

    private static int order(String event) {
        return List.of("ADDED", "ISSUED", "RETURNED").indexOf(event);
    }

    // ---------------------------------------------------------------- tickets and notifications

    @Test
    void ticketsGoToItAndItIsNotified() throws Exception {
        String title = "Printer " + unique();
        Response ticket = call(post("/api/tickets"), employee, "{\"title\":\"" + title + "\"}");
        assertEquals(200, ticket.status(), ticket.body());
        assertEquals("IT", ticket.json("$.queue"));
        assertEquals("MEDIUM", ticket.json("$.priority"));
        assertEquals("OPEN", ticket.json("$.status"));

        assertEquals(403, call(get("/api/tickets"), hr, null).status(), "HR cannot view all tickets");
        assertEquals(1, ((List<?>) call(get("/api/tickets?search=" + title), it, null).json("$")).size());

        Response resolved = call(patch("/api/tickets/" + ticket.id()), it, "{\"status\":\"RESOLVED\"}");
        assertNotNull(resolved.json("$.resolvedDate"));
        Response reopened = call(patch("/api/tickets/" + ticket.id()), it, "{\"status\":\"PENDING\"}");
        assertEquals("PENDING", reopened.json("$.status"));
        assertNull(reopened.json("$.resolvedDate"));

        Response notices = call(get("/api/notifications?unread=true"), it, null);
        assertTrue(notices.body().contains(title), "IT should get a notice for the new ticket");
    }

    @Test
    void notificationsCanBeMarkedRead() throws Exception {
        call(post("/api/tickets"), employee, "{\"title\":\"Notice " + unique() + "\"}");
        assertEquals(200, call(patch("/api/notifications/read-all"), it, null).status());
        assertEquals(0, ((List<?>) call(get("/api/notifications?unread=true"), it, null).json("$")).size());
    }

    // ---------------------------------------------------------------- self-service and dashboard

    @Test
    void selfServiceShowsOnlyMyOwnData() throws Exception {
        String u = unique();
        Response user = call(post("/api/auth/register"), admin, "{\"username\":\"me" + u + "\",\"email\":\"me" + u
                + "@example.com\",\"password\":\"Password1!\",\"role\":\"EMPLOYEE\"}");
        assertEquals(200, user.status(), user.body());
        long employeeId = createEmployee("Me " + u, "me" + u + "@example.com"); // linked by matching email
        String token = login("me" + u, "Password1!");

        call(post("/api/tickets"), token, "{\"title\":\"Mine\"}");
        call(post("/api/tickets"), it, "{\"title\":\"Not mine\"}");
        startProcess(employeeId, "ONBOARDING");

        assertEquals(employeeId, call(get("/api/me/employee"), token, null).id());
        assertEquals(List.of("Mine"), call(get("/api/me/tickets"), token, null).json("$[*].title"));
        assertEquals(1, ((List<?>) call(get("/api/me/processes"), token, null).json("$")).size());
        assertEquals(7, ((List<?>) call(get("/api/me/tasks"), token, null).json("$")).size());
        assertEquals(200, call(get("/api/me/equipment"), token, null).status());
    }

    @Test
    void dashboardSummaryHasTheMainSections() throws Exception {
        Response r = call(get("/api/dashboard/summary"), hr, null);
        assertEquals(200, r.status());
        for (String key : List.of("totalEmployees", "activeEmployees", "upcomingEmployees", "inactiveEmployees",
                "processes", "tasks", "equipment", "tickets")) {
            assertTrue(r.body().contains("\"" + key + "\""), "missing " + key + " in " + r.body());
        }
    }

    // ---------------------------------------------------------------- paging and errors

    @Test
    void pagingReturnsASliceWithTotalsInHeaders() throws Exception {
        createEmployee();
        createEmployee();
        createEmployee();
        int total = ((List<?>) call(get("/api/employees"), hr, null).json("$")).size();

        Response page = call(get("/api/employees?page=0&size=2"), hr, null);
        assertEquals(2, ((List<?>) page.json("$")).size());
        assertEquals(String.valueOf(total), page.header("X-Total-Count"));
        assertEquals(String.valueOf((total + 1) / 2), page.header("X-Total-Pages"));

        assertEquals(400, call(get("/api/employees?page=-1"), hr, null).status());
        assertEquals(400, call(get("/api/employees?size=500"), hr, null).status());
        for (String list : List.of("processes", "equipment", "tickets", "notifications")) {
            assertNotNull(call(get("/api/" + list + "?page=0&size=1"), admin, null).header("X-Total-Count"), list);
        }
    }

    @Test
    void errorsComeBackAsJson() throws Exception {
        Response badId = call(get("/api/employees/abc"), hr, null);
        assertEquals(400, badId.status());
        assertNotNull(badId.json("$.error"));
        assertEquals(404, call(get("/api/does-not-exist"), admin, null).status());
        assertEquals(405, call(delete("/api/dashboard/summary"), admin, null).status());
    }
}
