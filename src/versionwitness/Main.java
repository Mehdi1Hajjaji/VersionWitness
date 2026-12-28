package versionwitness;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("ui")) {
            WebUi.launch();
            return;
        }
        if (args.length == 4 && args[0].equals("keygen")) {
            keygen(args[1], args[2], Path.of(args[3]));
            return;
        }
        if (args.length >= 3 && args[0].equals("trust")) {
            List<Path> publicFiles = new ArrayList<>();
            for (int i = 2; i < args.length; i++) publicFiles.add(Path.of(args[i]));
            trust(Path.of(args[1]), publicFiles);
            return;
        }
        if (args.length == 6 && args[0].equals("append")) {
            append(Path.of(args[1]), Event.Kind.valueOf(args[2]), args[3],
                   Path.of(args[4]), Path.of(args[5]));
            return;
        }
        if (args.length == 2 && args[0].equals("demo")) {
            Demo.Bundle bundle = Demo.create(Path.of(args[1]));
            System.out.println("Trust SHA-256: " + bundle.trustHash());
            System.out.println("Valid packet: " + bundle.validPacket());
            System.out.println("Stale packet: " + bundle.stalePacket());
            System.out.println("Verify with: java -cp build/classes versionwitness.Main verify "
                    + bundle.validPacket() + " " + bundle.registry() + " "
                    + bundle.original() + " " + bundle.trustHash());
            return;
        }
        if (args.length == 5 && args[0].equals("verify")) {
            Verifier.Result result = Verifier.verify(Path.of(args[1]), Path.of(args[2]),
                                                     Path.of(args[3]), args[4]);
            if (result.valid()) {
                System.out.println("VALID: " + result.totalEvents() + " events; " + result.reason());
            } else {
                System.err.println("INVALID at event " + result.event() + ": " + result.reason());
                System.exit(2);
            }
            return;
        }
        System.err.println("Usage: Main ui | keygen ACTOR ROLE DIRECTORY | trust TRUST_FILE PUBLIC_FILES..."
                + " | append PACKET KIND ACTOR PRIVATE_KEY DOCUMENT"
                + " | verify PACKET TRUST DOCUMENT PINNED_TRUST_SHA256 | demo DIRECTORY");
        System.exit(1);
    }

    static void keygen(String actor, String role, Path directory) throws Exception {
        if (!actor.matches("[A-Za-z0-9._-]{1,64}"))
            throw new IllegalArgumentException("invalid actor ID");
        TrustRegistry.Role.valueOf(role);
        Files.createDirectories(directory);
        Path privateFile = directory.resolve(actor + ".private.der");
        Path publicFile = directory.resolve(actor + ".public.tsv");
        if (Files.exists(privateFile) || Files.exists(publicFile))
            throw new IllegalArgumentException("identity files already exist");
        KeyPair keys = Crypto.newKeyPair();
        Files.write(privateFile, keys.getPrivate().getEncoded(), StandardOpenOption.CREATE_NEW);
        try {
            Files.setPosixFilePermissions(privateFile,
                    Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
            // Permission attributes are unavailable on some filesystems.
        }
        Files.writeString(publicFile, actor + "\t" + role + "\t"
                + Crypto.publicKeyText(keys.getPublic()) + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW);
        System.out.println("Created " + privateFile + " and " + publicFile);
    }

    static void trust(Path target, List<Path> publicFiles) throws Exception {
        if (publicFiles.isEmpty()) throw new IllegalArgumentException("at least one public key is required");
        List<String> lines = new ArrayList<>();
        lines.add("VERSIONWITNESS-TRUST/1");
        for (Path file : publicFiles) {
            List<String> entry = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (entry.size() != 1) throw new IllegalArgumentException("one public entry per file is required");
            lines.add(entry.get(0));
        }
        Files.writeString(target, String.join("\n", lines) + "\n", StandardCharsets.UTF_8,
                          StandardOpenOption.CREATE_NEW);
        String hash = Crypto.sha256(target);
        try { TrustRegistry.load(target, hash); }
        catch (Exception problem) { Files.delete(target); throw problem; }
        System.out.println("Pinned trust SHA-256: " + hash);
    }

    static void append(Path packet, Event.Kind kind, String actor, Path privateKey,
                       Path document) throws Exception {
        List<String> lines;
        if (Files.exists(packet)) {
            lines = new ArrayList<>(Files.readAllLines(packet, StandardCharsets.UTF_8));
            if (lines.isEmpty() || !lines.get(0).equals("VERSIONWITNESS-PACKET/1"))
                throw new IllegalArgumentException("unsupported packet format");
        } else {
            lines = new ArrayList<>();
            lines.add("VERSIONWITNESS-PACKET/1");
        }
        String previous = lines.size() == 1 ? Event.GENESIS : Event.parse(lines.get(lines.size() - 1)).hash();
        Event event = Event.create(lines.size(), kind, actor, Crypto.sha256(document),
                                   previous, Crypto.privateKey(privateKey));
        lines.add(event.serialize());
        Path temporary = Files.createTempFile(packet.toAbsolutePath().getParent(), "vw-packet-", ".tmp");
        try {
            Files.writeString(temporary, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
            Files.move(temporary, packet, StandardCopyOption.ATOMIC_MOVE,
                       StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        System.out.println("Appended " + kind + " as event " + event.sequence);
    }
}
