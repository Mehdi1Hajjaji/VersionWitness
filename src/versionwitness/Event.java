package versionwitness;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.util.Base64;

final class Event {
    enum Kind { SUBMIT, REVISE, SUPERVISOR_APPROVE, COMPANY_APPROVE, FINALIZE }

    static final String GENESIS = "0".repeat(64);
    final int sequence;
    final Kind kind;
    final String actor;
    final String documentHash;
    final String previousHash;
    final byte[] signature;

    private Event(int sequence, Kind kind, String actor, String documentHash,
                  String previousHash, byte[] signature) {
        if (sequence < 1 || !actor.matches("[A-Za-z0-9._-]{1,64}")
                || !documentHash.matches("[0-9a-f]{64}")
                || !previousHash.matches("[0-9a-f]{64}") || signature.length != 64) {
            throw new IllegalArgumentException("invalid event fields");
        }
        this.sequence = sequence;
        this.kind = kind;
        this.actor = actor;
        this.documentHash = documentHash;
        this.previousHash = previousHash;
        this.signature = signature.clone();
    }

    static Event create(int sequence, Kind kind, String actor, String documentHash,
                        String previousHash, PrivateKey key) throws Exception {
        Event unsigned = new Event(sequence, kind, actor, documentHash, previousHash, new byte[64]);
        return new Event(sequence, kind, actor, documentHash, previousHash,
                         Crypto.sign(unsigned.canonical(), key));
    }

    static Event parse(String line) {
        String[] parts = line.split("\t", -1);
        if (parts.length != 6) throw new IllegalArgumentException("event must have six fields");
        return new Event(Integer.parseInt(parts[0]), Kind.valueOf(parts[1]), parts[2],
                         parts[3], parts[4], Base64.getDecoder().decode(parts[5]));
    }

    String serialize() {
        return sequence + "\t" + kind + "\t" + actor + "\t" + documentHash + "\t"
                + previousHash + "\t" + Base64.getEncoder().encodeToString(signature);
    }

    byte[] canonical() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (DataOutputStream data = new DataOutputStream(output)) {
            field(data, "VERSIONWITNESS-EVENT-V1");
            data.writeInt(sequence);
            field(data, kind.name());
            field(data, actor);
            field(data, documentHash);
            field(data, previousHash);
        }
        return output.toByteArray();
    }

    String hash() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(canonical());
        output.write(signature);
        return Crypto.sha256(output.toByteArray());
    }

    private static void field(DataOutputStream data, String value) throws Exception {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        data.writeInt(bytes.length);
        data.write(bytes);
    }
}
