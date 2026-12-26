package com.contactmanager.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.contactmanager.entity.User;
import com.contactmanager.repository.UserRepository;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/** Registration, login, token handling, profile and password change - through the real security chain. */
@ExtendWith(OutputCaptureExtension.class)
class AuthenticationFlowTest extends AbstractIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerThenLoginWithEmail() throws Exception {
        String email = uniqueEmail();
        register(email);

        mockMvc.perform(login(email.toUpperCase(Locale.ROOT), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email));
        mockMvc.perform(login(email, "WrongPassw0rd"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.message").value("Invalid email, phone number or password"));
    }

    @Test
    void registerWithPhoneOnlyThenLoginWithDifferentFormatting() throws Exception {
        String digits = String.valueOf(3_000_000_000L + ThreadLocalRandom.current().nextLong(999_999_999L));
        String prefix = digits.substring(0, 3);
        String rest = digits.substring(3);
        String body = "{\"firstName\":\"Sara\",\"lastName\":\"Ahmed\",\"phone\":\"+92 " + prefix + " " + rest
                + "\",\"password\":\"" + PASSWORD + "\"}";

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.phone").value("+92" + digits));

        mockMvc.perform(login("+92-" + prefix + "-" + rest, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void registeringTheSameEmailTwiceIsRejected() throws Exception {
        String email = uniqueEmail();
        register(email);

        String body = "{\"firstName\":\"Other\",\"lastName\":\"Person\",\"email\":\"" + email
                + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    /** Two simultaneous registrations can both pass the duplicate check; the database then rejects the second. */
    @Test
    void databaseConflictsDoNotLogTheEmailAddress(CapturedOutput output) throws Exception {
        String email = uniqueEmail();
        register(email);
        User duplicate = new User("Other", "Person", email, null, "hash");

        assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(output).doesNotContainIgnoringCase(email);
    }

    @Test
    void registrationNeedsAnEmailOrAPhoneNumber() throws Exception {
        String body = "{\"firstName\":\"Test\",\"lastName\":\"User\",\"password\":\"" + PASSWORD + "\"}";

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Provide an email address or a phone number to register"));
    }

    @Test
    void weakPasswordsAreRejected() throws Exception {
        String body = "{\"firstName\":\"Test\",\"lastName\":\"User\",\"email\":\"" + uniqueEmail()
                + "\",\"password\":\"short\"}";

        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void profileAndPasswordChange() throws Exception {
        String email = uniqueEmail();
        String token = register(email);

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.firstName").value("Test"));

        mockMvc.perform(put("/api/users/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Wrong1234\",\"newPassword\":\"NewPassw0rd\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));

        mockMvc.perform(put("/api/users/me/password")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"NewPassw0rd\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(login(email, PASSWORD)).andExpect(status().isUnauthorized());
        mockMvc.perform(login(email, "NewPassw0rd")).andExpect(status().isOk());
    }
}
