# Présenter VersionWitness avec précision

## Problème concret

Un dossier peut contenir des signatures cryptographiquement valides tout en ayant une décision finale injustifiée : les signatures portent sur une ancienne version du document. VersionWitness transforme cette question métier en propriété vérifiable : **la version finalisée doit être exactement celle approuvée par les deux rôles requis depuis sa dernière révision**.

## Ce qui existe aujourd'hui

- Application Java 17 hors ligne, avec une interface locale dans le navigateur et une interface en ligne de commande.
- Deux parcours fictifs visibles : dossier valide et révision qui rend les approbations précédentes obsolètes.
- Vérification des octets du document, signatures Ed25519, chaîne d'événements, registre de confiance épinglé, rôles et machine à états.
- Diagrammes de classes, d'états et de séquence ; scénarios adverses exécutables par `make test`.

L'interface web **affiche et vérifie**. La création des clés et l'ajout d'événements utilisent pour l'instant la ligne de commande. Il n'existe ni comptes distants, ni base de données partagée, ni service de signature légal. Ce n'est donc pas encore une plateforme de gestion administrative.

## Compétences que le projet démontre

| Domaine | Preuve dans le projet |
| --- | --- |
| Cryptographie appliquée | SHA-256, signatures Ed25519, encodage déterministe, validation d'une chaîne signée et limites d'un registre de clés |
| POO | Responsabilités séparées entre `Event`, `WorkflowPolicy`, `TrustRegistry`, `Verifier` et les interfaces |
| Analyse et conception SI | Acteurs, droits, transitions, version du document, règle de validation et diagrammes UML |
| Qualité logicielle | Parcours valide, contre-exemples, vérification hors ligne et compilation sans avertissements |

## Formulation pour un dossier de candidature

> J'ai conçu VersionWitness, un vérificateur hors ligne de parcours d'approbation documentaire. Le projet relie des signatures Ed25519 à la version exacte du document et à une machine à états métier. Il démontre par des contre-exemples qu'un journal entièrement signé peut rester insuffisant si une modification rend les approbations antérieures obsolètes. J'ai réalisé le modèle objet, les diagrammes UML, l'interface locale et les tests adverses.

## Ce qu'il ne faut pas revendiquer

Le projet ne prouve ni l'identité civile des signataires ni la valeur légale d'une signature électronique. Il ne garantit pas la disponibilité du journal, la protection des clés privées de démonstration ou l'indépendance d'un registre de confiance obtenu depuis la même source. Sa valeur est de rendre une règle métier **exécutable, vérifiable et explicable**, pas d'inventer une primitive cryptographique.

## Évolution possible

Une plateforme exigerait un modèle de déploiement, une gestion robuste des identités et des clés, des autorisations serveur, un stockage transactionnel, un registre de confiance distribué de manière indépendante, des journaux conservés hors du système et des essais avec de vrais utilisateurs. Ces éléments constituent une piste d'évolution, pas des capacités déjà livrées.
