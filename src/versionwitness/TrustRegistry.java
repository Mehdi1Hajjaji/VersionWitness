package versionwitness;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TrustRegistry {
    enum Role { STUDENT, SUPERVISOR, COMPANY, COORDINATOR }
    record Actor(Role role, PublicKey publicKey) { }

    private final Map<String, Actor> actors;

    private TrustRegistry(Map<String, Actor> actors) { this.actors = Map.copyOf(actors); }

    Actor get(String id) { return actors.get(id); }

    static TrustRegistry load(Path file, String expectedSha256) throws Exception {
        if (!expectedSha256.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("expected trust SHA-256 must be 64 lowercase hex characters");
        if (!Crypto.sha256(file).equals(expectedSha256))
            throw new IllegalArgumentException("trust registry hash differs from independently pinned hash");
        if (Files.size(file) > 1024 * 1024)
            throw new IllegalArgumentException("trust registry is too large");
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).equals("VERSIONWITNESS-TRUST/1"))
            throw new IllegalArgumentException("unsupported trust registry format");
        Map<String, Actor> actors = new HashMap<>();
        Set<String> publicKeys = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            String[] parts = lines.get(i).split("\t", -1);
            if (parts.length != 3 || !parts[0].matches("[A-Za-z0-9._-]{1,64}"))
                throw new IllegalArgumentException("invalid trust entry at line " + (i + 1));
            Actor actor = new Actor(Role.valueOf(parts[1]), Crypto.publicKey(parts[2]));
            if (actors.putIfAbsent(parts[0], actor) != null)
                throw new IllegalArgumentException("duplicate trusted actor: " + parts[0]);
            if (!publicKeys.add(Crypto.publicKeyText(actor.publicKey())))
                throw new IllegalArgumentException("one public key cannot represent multiple actors");
        }
        if (actors.isEmpty()) throw new IllegalArgumentException("empty trust registry");
        return new TrustRegistry(actors);
    }
}
