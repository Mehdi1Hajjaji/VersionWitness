# VersionWitness

Vérificateur local des approbations d'un document versionné.

[English documentation](README.en.md)

Un document est soumis, approuvé par deux personnes, puis modifié avant la décision finale. Les signatures précédentes restent valides, mais elles concernent l'ancienne version. VersionWitness vérifie les signatures, les rôles et l'ordre des événements pour déterminer si la version présentée a bien reçu les approbations requises.

Les exemples utilisent des données fictives.

![Interface locale montrant le refus d'une approbation devenue obsolète](docs/interface-preview.png)

## Exécution

Prérequis : JDK 17+ et `make`. Le projet n'utilise aucune dépendance externe. Pour lancer la démonstration :

```bash
make ui
```

`make ui` affiche une adresse `http://127.0.0.1:...` à ouvrir dans le navigateur. Deux dossiers sont disponibles : un parcours valide et une révision qui invalide les approbations précédentes. L'empreinte du registre est déjà renseignée pour ces exemples. Pour vérifier vos propres fichiers, indiquez leurs chemins et l'empreinte attendue du registre. Arrêtez le serveur local avec `Ctrl+C`.

Pour examiner les mêmes dossiers en ligne de commande :

```bash
make demo
TRUST_SHA=$(sha256sum build/demo/trust.tsv | cut -d' ' -f1)
java -cp build/classes versionwitness.Main verify \
  build/demo/valid.packet build/demo/trust.tsv build/demo/mission-v1.txt "$TRUST_SHA"
java -cp build/classes versionwitness.Main verify \
  build/demo/stale.packet build/demo/trust.tsv build/demo/mission-v2.txt "$TRUST_SHA"
```

Le premier dossier renvoie `VALID`. Le second renvoie `INVALID at event 5: current document version lacks both fresh approvals` avec le code de sortie `2`. Les messages de la CLI sont en anglais. Le calcul du SHA dans ces commandes sert à exécuter la démonstration ; pour vos propres dossiers, obtenez l'empreinte attendue du registre par un canal indépendant.

Lancez `make test` pour exécuter les scénarios de vérification et les contre-exemples.

## Créer un dossier

```bash
mkdir -p build/keys
java -cp build/classes versionwitness.Main keygen alice STUDENT build/keys
java -cp build/classes versionwitness.Main keygen mentor SUPERVISOR build/keys
java -cp build/classes versionwitness.Main keygen host COMPANY build/keys
java -cp build/classes versionwitness.Main keygen office COORDINATOR build/keys
java -cp build/classes versionwitness.Main trust build/trust.tsv build/keys/*.public.tsv
java -cp build/classes versionwitness.Main append build/mission.packet SUBMIT alice build/keys/alice.private.der build/demo/mission-v1.txt
java -cp build/classes versionwitness.Main append build/mission.packet SUPERVISOR_APPROVE mentor build/keys/mentor.private.der build/demo/mission-v1.txt
java -cp build/classes versionwitness.Main append build/mission.packet COMPANY_APPROVE host build/keys/host.private.der build/demo/mission-v1.txt
java -cp build/classes versionwitness.Main append build/mission.packet FINALIZE office build/keys/office.private.der build/demo/mission-v1.txt
```

Les clés privées générées par `keygen` sont stockées sans chiffrement dans `build/`, exclu de Git. Cette commande est destinée aux essais locaux. Les rôles du registre sont déclarés par son créateur ; l'outil ne vérifie pas l'identité réelle des signataires.

## Ce que vérifie l'outil

- SHA-256 des **octets exacts** du document présenté et de la version finalisée.
- Signatures Ed25519 sur des événements encodés de façon déterministe, avec séparation de domaine.
- Chaîne de hachages des événements, numérotation continue et registre de clés publiques dont l'empreinte doit être fixée par le vérificateur. Une même clé ne peut pas représenter plusieurs acteurs.
- Rôle de chaque signataire et transitions du parcours : `SUBMIT`, approbations de l'encadrant et de l'entreprise, `FINALIZE`.
- `REVISE` remplace la version active et invalide les approbations précédentes. Les deux rôles doivent alors approuver la nouvelle version.

Les [diagrammes d'états](docs/diagramme-etats.puml), [de classes](docs/diagramme-classes.puml) et [de séquence](docs/diagramme-sequence.puml) décrivent le parcours et les composants. La compilation utilise `--release 17 -Xlint:all -Werror`. Les tests couvrent notamment les approbations périmées, la modification du document, les signatures altérées, les rôles erronés et une révision suivie de nouvelles approbations.

## Périmètre

La vérification porte sur un document, un journal signé et un registre de clés dont l'empreinte est fournie séparément. Elle ne fournit ni identification civile, ni horodatage certifié, ni stockage partagé. Une copie du journal doit être conservée ailleurs pour détecter sa disparition complète. L'interface web sert à consulter et vérifier les dossiers ; la création des événements se fait en ligne de commande.
