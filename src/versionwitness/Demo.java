package versionwitness;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Demo {
    record Bundle(Path registry, Path validPacket, Path stalePacket, Path original,
                  Path revision, String trustHash) { }

    static Bundle create(Path directory) throws Exception {
        Files.createDirectories(directory);
        Path original = directory.resolve("mission-v1.txt");
        Path revision = directory.resolve("mission-v2.txt");
        Files.writeString(original, "Fictional internship mission: document analysis.\n", StandardCharsets.UTF_8);
        Files.writeString(revision, "Fictional internship mission: document analysis and verification.\n",
                          StandardCharsets.UTF_8);
        Map<String, KeyPair> keys = new LinkedHashMap<>();
        for (String id : List.of("student", "supervisor", "company", "coordinator"))
            keys.put(id, Crypto.newKeyPair());
        Path registry = directory.resolve("trust.tsv");
        List<String> trust = new ArrayList<>();
        trust.add("VERSIONWITNESS-TRUST/1");
        trust.add("student\tSTUDENT\t" + Crypto.publicKeyText(keys.get("student").getPublic()));
        trust.add("supervisor\tSUPERVISOR\t" + Crypto.publicKeyText(keys.get("supervisor").getPublic()));
        trust.add("company\tCOMPANY\t" + Crypto.publicKeyText(keys.get("company").getPublic()));
        trust.add("coordinator\tCOORDINATOR\t" + Crypto.publicKeyText(keys.get("coordinator").getPublic()));
        Files.writeString(registry, String.join("\n", trust) + "\n", StandardCharsets.UTF_8);
        String oldHash = Crypto.sha256(original);
        String newHash = Crypto.sha256(revision);
        Path valid = directory.resolve("valid.packet");
        Path stale = directory.resolve("stale.packet");
        writePacket(valid, keys, List.of(
            new Step(Event.Kind.SUBMIT, "student", oldHash),
            new Step(Event.Kind.SUPERVISOR_APPROVE, "supervisor", oldHash),
            new Step(Event.Kind.COMPANY_APPROVE, "company", oldHash),
            new Step(Event.Kind.FINALIZE, "coordinator", oldHash)
        ));
        writePacket(stale, keys, List.of(
            new Step(Event.Kind.SUBMIT, "student", oldHash),
            new Step(Event.Kind.SUPERVISOR_APPROVE, "supervisor", oldHash),
            new Step(Event.Kind.COMPANY_APPROVE, "company", oldHash),
            new Step(Event.Kind.REVISE, "student", newHash),
            new Step(Event.Kind.FINALIZE, "coordinator", newHash)
        ));
        return new Bundle(registry, valid, stale, original, revision, Crypto.sha256(registry));
    }

    record Step(Event.Kind kind, String actor, String documentHash) { }

    static void writePacket(Path target, Map<String, KeyPair> keys, List<Step> steps) throws Exception {
        List<String> lines = new ArrayList<>();
        lines.add("VERSIONWITNESS-PACKET/1");
        String previous = Event.GENESIS;
        int sequence = 1;
        for (Step step : steps) {
            Event event = Event.create(sequence++, step.kind, step.actor, step.documentHash,
                                       previous, keys.get(step.actor).getPrivate());
            lines.add(event.serialize());
            previous = event.hash();
        }
        Files.writeString(target, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }
}
