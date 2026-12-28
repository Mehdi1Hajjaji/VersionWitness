package versionwitness;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class Verifier {
    record Result(boolean valid, int event, String reason, int totalEvents) { }

    static Result verify(Path packet, Path registry, Path document, String trustHash) {
        int eventNumber = 0;
        try {
            TrustRegistry trust = TrustRegistry.load(registry, trustHash);
            if (Files.size(packet) > 1024 * 1024)
                throw new IllegalArgumentException("packet is too large");
            List<String> lines = Files.readAllLines(packet, StandardCharsets.UTF_8);
            if (lines.size() < 2 || !lines.get(0).equals("VERSIONWITNESS-PACKET/1"))
                throw new IllegalArgumentException("unsupported or empty packet");
            WorkflowPolicy policy = new WorkflowPolicy();
            String previous = Event.GENESIS;
            for (int index = 1; index < lines.size(); index++) {
                eventNumber = index;
                Event event = Event.parse(lines.get(index));
                if (event.sequence != index)
                    throw new IllegalArgumentException("sequence gap or reordered event");
                if (!event.previousHash.equals(previous))
                    throw new IllegalArgumentException("broken signed event chain");
                TrustRegistry.Actor actor = trust.get(event.actor);
                if (actor == null) throw new IllegalArgumentException("actor is absent from pinned trust registry");
                if (!Crypto.verify(event.canonical(), event.signature, actor.publicKey()))
                    throw new IllegalArgumentException("invalid Ed25519 signature");
                policy.apply(event, actor.role());
                previous = event.hash();
            }
            if (!policy.finalized())
                throw new IllegalArgumentException("workflow did not reach FINALIZE");
            if (!policy.currentHash().equals(Crypto.sha256(document)))
                throw new IllegalArgumentException("provided document does not match finalized version");
            return new Result(true, 0, "all signatures, roles, transitions and document bytes match", lines.size() - 1);
        } catch (Exception exception) {
            return new Result(false, eventNumber, exception.getMessage(), eventNumber);
        }
    }
}
