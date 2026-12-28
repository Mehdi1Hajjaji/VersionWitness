# VersionWitness

**Vérification indépendante des décisions prises sur une version précise d'un document.**

[English documentation](README.en.md)

Dans un suivi de stage, un étudiant peut modifier sa fiche de mission après que l'encadrant et l'entreprise l'ont approuvée. Un simple journal de signatures peut alors montrer deux signatures valides sans démontrer qu'elles concernent **la version finalement retenue**. VersionWitness est un prototype Java qui vérifie ensemble les octets du document, les rôles, les signatures et le cycle d'approbation. Il donne le premier événement qui explique un refus.

Le scénario est inspiré du problème de versions et de décisions dispersées étudié en analyse et conception d'un système d'information. Il utilise un dossier **entièrement fictif** et ne contient aucun document ni témoignage du cours.

![Interface locale montrant le refus d'une approbation devenue obsolète](docs/interface-preview.png)

## Exécution

Prérequis : JDK 17+ et `make`. Aucune bibliothèque externe, aucun serveur distant, aucune blockchain. Pour voir le projet immédiatement après le clonage :

```bash
make ui
```

`make ui` affiche une adresse `http://127.0.0.1:...` à ouvrir dans le navigateur. L'application reste sur cet ordinateur et présente deux dossiers fictifs : un parcours valide et une révision qui invalide les approbations précédentes. **Aucune empreinte à saisir pour ces exemples.** Arrêtez-la avec `Ctrl+C`. Pour vérifier vos propres fichiers, indiquez leurs chemins et l'empreinte attendue du registre de confiance. L'interface n'envoie rien à un serveur distant.

Pour examiner les mêmes dossiers en ligne de commande :

```bash
make demo
TRUST_SHA=$(sha256sum build/demo/trust.tsv | cut -d' ' -f1)
java -cp build/classes versionwitness.Main verify \
  build/demo/valid.packet build/demo/trust.tsv build/demo/mission-v1.txt "$TRUST_SHA"
java -cp build/classes versionwitness.Main verify \
  build/demo/stale.packet build/demo/trust.tsv build/demo/mission-v2.txt "$TRUST_SHA"
```

Le premier dossier renvoie `VALID`. Le second renvoie `INVALID at event 5: current document version lacks both fresh approvals` et le code de sortie `2` : la fiche a changé après les deux approbations. Le SHA du registre calculé dans cet exemple sert **uniquement à la démonstration** ; dans un vrai processus, le vérificateur doit recevoir cette empreinte par un canal indépendant.

Lancez `make test` pour exécuter les scénarios de vérification et les contre-exemples.

## Créer un parcours fictif personnalisé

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

Les clés privées générées ici sont stockées sans chiffrement dans `build/`, exclu de Git. **Ne pas utiliser ces clés de démonstration pour de vraies approbations.** Les acteurs et rôles du registre sont déclarés par l'opérateur du test ; le prototype ne prouve pas leur identité réelle.

## Ce que vérifie l'outil

- SHA-256 des **octets exacts** du document présenté et de la version finalisée.
- Signatures Ed25519 sur des événements encodés de façon déterministe, avec séparation de domaine.
- Chaîne de hachages des événements, numérotation continue et registre de clés publiques dont l'empreinte doit être fixée par le vérificateur. Une même clé ne peut pas représenter plusieurs acteurs.
- Rôle de chaque signataire et transitions du parcours : `SUBMIT`, approbations de l'encadrant et de l'entreprise, `FINALIZE`.
- `REVISE` remplace la version active et invalide les approbations précédentes. Les deux rôles doivent alors approuver la nouvelle version.

Le [diagramme d'états](docs/diagramme-etats.puml) décrit la règle métier ; le [diagramme de classes](docs/diagramme-classes.puml) montre la séparation entre modèle, politique, cryptographie et vérification ; le [diagramme de séquence](docs/diagramme-sequence.puml) montre un refus après révision. La [note de présentation](docs/presentation-projet.md) précise ce que le projet démontre pour un dossier de candidature. La compilation utilise `--release 17 -Xlint:all -Werror`. Les essais couvrent un parcours valide, une révision suivie de nouvelles approbations et des cas adverses : changement du fichier, signature modifiée, registre non épinglé, rôle erroné, clé partagée entre rôles, réordonnancement, troncature et approbations périmées.

## Limites honnêtes

VersionWitness **n'est pas** un service de signature électronique légal, une PKI ni un système de stockage confidentiel. Le registre de confiance doit être établi indépendamment : épingler une empreinte calculée à partir d'un registre déjà contrôlé par l'attaquant ne suffit pas. Les signatures prouvent une relation avec les clés fournies, pas l'identité civile des personnes. Les dates ne sont pas horodatées par un tiers de confiance, les clés privées de démonstration ne sont pas protégées par un coffre, et plusieurs processus ne doivent pas écrire simultanément le même paquet. Une suppression de tout le paquet n'est pas détectable sans copie conservée ailleurs.

Le projet n'invente pas la signature numérique ni la gestion de versions. Sa contribution de portfolio est l'**intégration exécutable et testable** de cryptographie appliquée, conception orientée objet et analyse d'un processus métier. [L'API Java Signature](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/security/Signature.html) fournit la primitive de signature ; le prototype vérifie en plus que la décision signée concerne toujours la bonne version et respecte la politique du parcours.

**Description courte pour portfolio :** outil Java 17 de vérification hors ligne des approbations d'un dossier, liant signatures Ed25519, empreinte du document, rôles et machine à états ; tests adverses détectant les approbations devenues obsolètes après révision.
