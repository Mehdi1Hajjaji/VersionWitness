# VersionWitness

**Independent verification of decisions bound to an exact document version.**

[Documentation en français](README.md)

In an internship workflow, a student may revise a mission document after a supervisor and company have approved it. Two valid signatures alone do not prove that they apply to the **final version**. VersionWitness is a Java prototype that checks document bytes, actor roles, signatures, and workflow transitions together. It reports the first event that explains a rejection.

The scenario draws on versioning and scattered-decision problems studied in information-system analysis. The demo uses **fictional data only** and contains no coursework documents or interview material.

![Local interface showing the rejection of stale approvals](docs/interface-preview.png)

## Quick start

Requirements: JDK 17+ and `make`. No external libraries, remote server, or blockchain. To see the project immediately after cloning:

```bash
make ui
```

`make ui` prints a `http://127.0.0.1:...` address to open in your browser. The app stays on this computer and shows two fictional dossiers: a valid workflow and a revision that invalidates earlier approvals. **No hash needs to be entered for these examples.** Stop it with `Ctrl+C`. To verify your own files, provide their paths and the independently expected trust-registry hash. The interface sends nothing to a remote server.

To inspect the same dossiers on the command line:

```bash
make demo
TRUST_SHA=$(sha256sum build/demo/trust.tsv | cut -d' ' -f1)
java -cp build/classes versionwitness.Main verify \
  build/demo/valid.packet build/demo/trust.tsv build/demo/mission-v1.txt "$TRUST_SHA"
java -cp build/classes versionwitness.Main verify \
  build/demo/stale.packet build/demo/trust.tsv build/demo/mission-v2.txt "$TRUST_SHA"
```

The first packet returns `VALID`. The second returns `INVALID at event 5: current document version lacks both fresh approvals` with exit code `2`: the document was revised after both approvals. Computing the trust hash from the same directory is suitable **only for this demo**. In a real process, a verifier must obtain the pinned registry hash through an independent channel.

Run `make test` to execute verification scenarios and counterexamples.

## What it verifies

- SHA-256 of the **exact bytes** of the presented and finalized document.
- Ed25519 signatures over deterministically encoded, domain-separated events.
- Hash-linked event order, continuous sequence numbers, and a public-key registry pinned by the verifier. One key cannot represent multiple actors.
- Signer roles and business transitions: student submission, supervisor approval, company approval, and coordinator finalization.
- A revision resets approvals; the two roles must approve the new version.

The [state diagram](docs/diagramme-etats.puml) captures the business policy, the [class diagram](docs/diagramme-classes.puml) separates the model, policy, cryptography, and verifier, and the [sequence diagram](docs/diagramme-sequence.puml) shows a refusal after revision. The [project presentation](docs/presentation-projet.md) states the application scope and portfolio claims in French. `make test` covers a valid revision followed by fresh approvals and adversarial traces, including stale approvals, tampered signatures, changed documents, role changes, shared keys, reordering, and truncation. The project compiles with `--release 17 -Xlint:all -Werror`.

For a custom fictional workflow, the CLI provides `keygen ACTOR ROLE DIRECTORY`, `trust TRUST_FILE PUBLIC_FILES...`, and `append PACKET KIND ACTOR PRIVATE_KEY DOCUMENT`. The French README contains a complete command example. Generated private keys are **unencrypted demonstration keys** under the Git-ignored `build/` directory; do not use them for real approvals.

## Trust and scope

VersionWitness is **not** a legal electronic-signature service, PKI, or confidential document store. The trust registry must be independently established; a hash copied from an attacker-controlled registry offers no protection. A valid signature relates an event to a supplied key, not to a civil identity. There is no trusted timestamp, production key vault, or concurrent packet-writer protocol. Deletion of the entire packet cannot be detected without an independent retained copy.

The project does not claim to invent signatures or version control. Its portfolio contribution is an **executable, adversarially tested integration** of applied cryptography, object-oriented design, and information-system workflow analysis. The [Java Signature API](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/security/Signature.html) supplies the signing primitive; this verifier additionally checks that each signed decision still addresses the current document version and is allowed by the workflow.

**Portfolio summary:** Built a Java 17 offline workflow verifier that binds Ed25519 signatures, document hashes, actor roles, and state transitions, with adversarial tests showing how revisions invalidate earlier approvals.
