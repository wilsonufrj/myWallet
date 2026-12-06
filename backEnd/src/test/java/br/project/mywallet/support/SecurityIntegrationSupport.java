package br.project.mywallet.support;

import br.project.mywallet.application.dto.RegisterRequest;
import java.nio.file.Files;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class SecurityIntegrationSupport {
    public static final String PASSWORD = "Test-password-123";
    private static final java.nio.file.Path KEY_DIRECTORY = createKeys();

    private static java.nio.file.Path createKeys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var keys = generator.generateKeyPair();
            var directory = Files.createTempDirectory("mywallet-test-keys-");
            Files.writeString(directory.resolve("private.pem"), pem("PRIVATE KEY", keys.getPrivate().getEncoded()));
            Files.writeString(directory.resolve("public.pem"), pem("PUBLIC KEY", keys.getPublic().getEncoded()));
            return directory;
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }

    private static String pem(String type, byte[] value) {
        return "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(value)
                + "\n-----END " + type + "-----\n";
    }

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry properties) {
        properties.add("mywallet.projection.enabled", () -> "false");
        properties.add("security.auth.private-key", () -> KEY_DIRECTORY.resolve("private.pem").toUri().toString());
        properties.add("security.auth.public-key", () -> KEY_DIRECTORY.resolve("public.pem").toUri().toString());
        properties.add("security.auth.secure-cookies", () -> "false");
    }

    protected RegisterRequest registration(String email) {
        return new RegisterRequest("u" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                "Ana", email, PASSWORD, null);
    }
}
