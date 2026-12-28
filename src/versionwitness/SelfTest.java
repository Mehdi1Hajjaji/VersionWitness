package versionwitness;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Dependency-free adversarial tests for the executable workflow and verifier. */
public final class SelfTest {
    private SelfTest() { }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("versionwitness-tests-");
        try {
            Demo.Bundle bundle = Demo.create(root);
            check(Verifier.verify(bundle.validPacket(), bundle.registry(), bundle.original(),
                                  bundle.trustHash()).valid(), "valid packet was rejected");
            invalid(bundle.stalePacket(), bundle.registry(), bundle.revision(), bundle.trustHash(),
                    "fresh approvals");
            invalid(bundle.validPacket(), bundle.registry(), bundle.revision(), bundle.trustHash(),
                    "provided document does not match");
            invalid(bundle.validPacket(), bundle.registry(), bundle.original(), Event.GENESIS,
                    "trust registry hash differs");

            List<String> tampered = new ArrayList<>(Files.readAllLines(bundle.validPacket()));
            String[] fields = tampered.get(2).split("\t");
            fields[5] = (fields[5].startsWith("A") ? "B" : "A") + fields[5].substring(1);
            tampered.set(2, String.join("\t", fields));
            Path modifiedSignature = root.resolve("tampered-signature.packet");
            Files.write(modifiedSignature, tampered, StandardCharsets.UTF_8);
            invalid(modifiedSignature, bundle.registry(), bundle.original(), bundle.trustHash(),
                    "invalid Ed25519 signature");

            List<String> reordered = new ArrayList<>(Files.readAllLines(bundle.validPacket()));
            String third = reordered.get(3);
            reordered.set(3, reordered.get(2));
            reordered.set(2, third);
            Path reorderedPacket = root.resolve("reordered.packet");
            Files.write(reorderedPacket, reordered, StandardCharsets.UTF_8);
            invalid(reorderedPacket, bundle.registry(), bundle.original(), bundle.trustHash(),
                    "sequence gap");

            List<String> truncated = new ArrayList<>(Files.readAllLines(bundle.validPacket()));
            truncated.remove(truncated.size() - 1);
            Path incomplete = root.resolve("incomplete.packet");
            Files.write(incomplete, truncated, StandardCharsets.UTF_8);
            invalid(incomplete, bundle.registry(), bundle.original(), bundle.trustHash(),
                    "did not reach FINALIZE");

            String wrongRole = Files.readString(bundle.registry()).replace(
                    "supervisor\tSUPERVISOR\t", "supervisor\tCOMPANY\t");
            Path alteredTrust = root.resolve("altered-trust.tsv");
            Files.writeString(alteredTrust, wrongRole);
            invalid(bundle.validPacket(), alteredTrust, bundle.original(), Crypto.sha256(alteredTrust),
                    "requires SUPERVISOR role");

            List<String> trustLines = Files.readAllLines(bundle.registry());
            String supervisorKey = trustLines.get(2).split("\t")[2];
            String[] companyFields = trustLines.get(3).split("\t");
            trustLines.set(3, companyFields[0] + "\t" + companyFields[1] + "\t" + supervisorKey);
            Path sharedKeyTrust = root.resolve("shared-key-trust.tsv");
            Files.write(sharedKeyTrust, trustLines, StandardCharsets.UTF_8);
            invalid(bundle.validPacket(), sharedKeyTrust, bundle.original(), Crypto.sha256(sharedKeyTrust),
                    "one public key cannot represent multiple actors");

            Path cli = root.resolve("cli");
            for (String[] identity : new String[][] {
                    {"alice", "STUDENT"}, {"mentor", "SUPERVISOR"},
                    {"host", "COMPANY"}, {"office", "COORDINATOR"}
            }) Main.keygen(identity[0], identity[1], cli);
            Path cliTrust = cli.resolve("trust.tsv");
            Main.trust(cliTrust, List.of(cli.resolve("alice.public.tsv"),
                    cli.resolve("mentor.public.tsv"), cli.resolve("host.public.tsv"),
                    cli.resolve("office.public.tsv")));
            Path cliPacket = cli.resolve("workflow.packet");
            Main.append(cliPacket, Event.Kind.SUBMIT, "alice", cli.resolve("alice.private.der"), bundle.original());
            Main.append(cliPacket, Event.Kind.COMPANY_APPROVE, "host", cli.resolve("host.private.der"), bundle.original());
            Main.append(cliPacket, Event.Kind.SUPERVISOR_APPROVE, "mentor", cli.resolve("mentor.private.der"), bundle.original());
            Main.append(cliPacket, Event.Kind.FINALIZE, "office", cli.resolve("office.private.der"), bundle.original());
            check(Verifier.verify(cliPacket, cliTrust, bundle.original(), Crypto.sha256(cliTrust)).valid(),
                  "CLI-generated packet was rejected");
            Path revisedPacket = cli.resolve("revised-workflow.packet");
            Main.append(revisedPacket, Event.Kind.SUBMIT, "alice", cli.resolve("alice.private.der"), bundle.original());
            Main.append(revisedPacket, Event.Kind.SUPERVISOR_APPROVE, "mentor", cli.resolve("mentor.private.der"), bundle.original());
            Main.append(revisedPacket, Event.Kind.COMPANY_APPROVE, "host", cli.resolve("host.private.der"), bundle.original());
            Main.append(revisedPacket, Event.Kind.REVISE, "alice", cli.resolve("alice.private.der"), bundle.revision());
            Main.append(revisedPacket, Event.Kind.SUPERVISOR_APPROVE, "mentor", cli.resolve("mentor.private.der"), bundle.revision());
            Main.append(revisedPacket, Event.Kind.COMPANY_APPROVE, "host", cli.resolve("host.private.der"), bundle.revision());
            Main.append(revisedPacket, Event.Kind.FINALIZE, "office", cli.resolve("office.private.der"), bundle.revision());
            check(Verifier.verify(revisedPacket, cliTrust, bundle.revision(), Crypto.sha256(cliTrust)).valid(),
                  "fresh approvals after revision were rejected");
            System.out.println("11 scenarios passed: valid, stale, changed document, unpinned trust, "
                    + "tampered signature, reordered trace, truncated trace, role mismatch, "
                    + "shared key rejection, CLI workflow, fresh approvals after revision.");
        } finally {
            try (var files = Files.walk(root)) {
                files.sorted((a, b) -> b.compareTo(a)).forEach(path -> {
                    try { Files.delete(path); }
                    catch (Exception exception) { throw new IllegalStateException(exception); }
                });
            }
        }
    }

    private static void invalid(Path packet, Path registry, Path document, String trustHash,
                                String expectedReason) {
        Verifier.Result result = Verifier.verify(packet, registry, document, trustHash);
        check(!result.valid() && result.reason().contains(expectedReason),
              "expected '" + expectedReason + "', got: " + result.reason());
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
