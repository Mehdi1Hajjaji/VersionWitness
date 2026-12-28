# VersionWitness

Local verifier for approvals on versioned documents.

[Documentation en français](README.md)

A document is submitted, approved by two people, and revised before finalization. The earlier signatures remain valid, but they refer to the old version. VersionWitness checks signatures, roles, and event order to determine whether the presented version received the required approvals.

The examples use fictional data.

![Local interface showing the rejection of stale approvals](docs/interface-preview.png)

## Quick start

Requirements: JDK 17+ and `make`. No external dependencies. To run the demo:

```bash
make ui
```

`make ui` prints a `http://127.0.0.1:...` address to open in your browser. It shows a valid workflow and a revision that invalidates earlier approvals. The registry hash is filled in for both examples. To verify your own files, provide their paths and the expected registry hash. Stop the local server with `Ctrl+C`.

To inspect the same dossiers on the command line:

```bash
make demo
TRUST_SHA=$(sha256sum build/demo/trust.tsv | cut -d' ' -f1)
java -cp build/classes versionwitness.Main verify \
  build/demo/valid.packet build/demo/trust.tsv build/demo/mission-v1.txt "$TRUST_SHA"
java -cp build/classes versionwitness.Main verify \
  build/demo/stale.packet build/demo/trust.tsv build/demo/mission-v2.txt "$TRUST_SHA"
```

The first packet returns `VALID`. The second returns `INVALID at event 5: current document version lacks both fresh approvals` with exit code `2`. Computing the registry hash from the same directory runs the demo; for your own dossiers, obtain the expected hash through an independent channel.

Run `make test` to execute verification scenarios and counterexamples.

## What it verifies

- SHA-256 of the **exact bytes** of the presented and finalized document.
- Ed25519 signatures over deterministically encoded, domain-separated events.
- Hash-linked event order, continuous sequence numbers, and a public-key registry pinned by the verifier. One key cannot represent multiple actors.
- Signer roles and business transitions: student submission, supervisor approval, company approval, and coordinator finalization.
- A revision resets approvals; the two roles must approve the new version.

The [state](docs/diagramme-etats.puml), [class](docs/diagramme-classes.puml), and [sequence](docs/diagramme-sequence.puml) diagrams describe the workflow and components. `make test` covers stale approvals, tampered signatures, changed documents, incorrect roles, and a revision followed by fresh approvals. The project compiles with `--release 17 -Xlint:all -Werror`.

For a custom workflow, the CLI provides `keygen ACTOR ROLE DIRECTORY`, `trust TRUST_FILE PUBLIC_FILES...`, and `append PACKET KIND ACTOR PRIVATE_KEY DOCUMENT`. The French README contains a command example. `keygen` writes unencrypted private keys under the Git-ignored `build/` directory and is intended for local tests.

## Scope

Verification uses a document, a signed event log, and a key registry whose expected hash is supplied separately. The tool does not provide legal identity checks, certified timestamps, or shared storage. Keep an independent copy of the log if complete deletion must be detectable. The browser interface reads and verifies dossiers; events are created through the CLI.
