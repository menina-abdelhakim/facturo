# Facturo — facturation pour petite structure

Gérer ses clients, émettre des factures avec calcul automatique de la TVA, et suivre
lesquelles sont payées.

Spring Boot 3.5 · PostgreSQL · Flyway · Angular 20

![CI](https://github.com/menina-abdelhakim/facturo/actions/workflows/ci.yml/badge.svg)

### ▶︎ [Démo en ligne](https://facturo-gilt.vercel.app) — `admin@facturo.dev` / `demo1234`

[Exemple de facture PDF générée par l'application](docs/exemple-facture.pdf)

> L'API tourne sur une offre gratuite qui met le conteneur en veille. Le premier
> chargement peut demander 20 à 30 secondes, le temps que la JVM redémarre ; les
> suivants sont immédiats.

![Tableau de bord](docs/tableau-de-bord.png)

<details>
<summary>Autres écrans</summary>

**Liste des factures, filtres et recherche**

![Factures](docs/factures.png)

**Fiche client et historique**

![Fiche client](docs/fiche-client.png)

**Détail d'une facture**

![Détail](docs/detail-facture.png)

**Connexion**

![Connexion](docs/connexion.png)

</details>

## Démarrage

Prérequis : JDK 17, Node 22, Docker. Le wrapper `./mvnw` dispense d'installer Maven.

```bash
docker compose up -d                 # PostgreSQL sur le port 5434
cd api && ./mvnw spring-boot:run     # API sur :8080
cd web && npm install && npm start   # interface sur :4200
```

L'interface appelle l'API via le proxy du serveur Angular : même origine en
développement, donc aucun préflight CORS.

L'API écoute sur http://localhost:8080. Flyway applique les migrations au démarrage.

### Données de démonstration

La migration `V3` installe un jeu présentable : 5 clients, 11 factures réparties sur six
mois, dont 5 payées, 3 impayées échues, une envoyée non échue, un brouillon et une
annulation. Une facture mélange deux taux de TVA (20 % et 5,5 %).

Les dates sont calculées à partir de `CURRENT_DATE`, jamais figées : sinon la
démonstration vieillirait, l'histogramme se viderait mois après mois et les retards
deviendraient absurdes au bout d'un an.

### Comptes de démonstration

| Email | Rôle | Mot de passe |
|---|---|---|
| `admin@facturo.dev` | ADMIN | `demo1234` |
| `user@facturo.dev` | USER | `demo1234` |

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@facturo.dev","password":"demo1234"}' | jq -r .token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/clients
```

## Fonctionnalités

- **Tableau de bord** : facturé, encaissé, en attente, en retard, taux de recouvrement,
  histogramme des six derniers mois et liste des factures à relancer.
- **Clients** : CRUD, fiche avec historique de facturation et encours.
- **Factures** : création multi-lignes avec plusieurs taux de TVA, aperçu des totaux
  pendant la saisie, cycle brouillon → envoyée → payée, édition d'un brouillon,
  duplication, export PDF.
- **Recherche et filtres** par statut, par client, par numéro — l'état vit dans l'URL,
  donc une vue filtrée se partage et revient avec le bouton précédent.
- **Rôles** : un utilisateur gère clients et factures, un administrateur peut supprimer.

## Choix techniques

**Les montants sont des entiers, en centimes.** `0.1 + 0.2` ne vaut pas `0.3` en
virgule flottante binaire, et une facture qui ne tombe pas juste au centime est un
vrai défaut. Les calculs intermédiaires passent par `BigDecimal`.

**Les taux de TVA sont en points de base** (2000 = 20,00 %). Le taux français de
5,5 % est ainsi exactement représentable, ce qu'un pourcentage stocké en entier ne
permettrait pas.

**La TVA est arrondie par taux, pas par ligne.** On additionne la base imposable de
chaque taux, puis on arrondit une seule fois. Arrondir chaque ligne accumule l'erreur
et peut décaler le total de plusieurs centimes sur une facture longue. L'arrondi est
`HALF_UP` (arrondi commercial) et non le `HALF_EVEN` par défaut de Java, qui
arrondirait 0,005 vers le bas une fois sur deux.

**Les totaux sont figés sur la facture**, pas recalculés à la lecture. Une facture est
un document légal : un changement de tarif ou de taux ne doit pas modifier
rétroactivement un document déjà envoyé.

**La numérotation passe par un compteur verrouillé** (`SELECT … FOR UPDATE`), pas par
un `MAX(numéro) + 1` qui attribuerait le même numéro à deux requêtes simultanées. La
numérotation des factures doit être séquentielle et sans trou.

**`ddl-auto: validate`.** Flyway est propriétaire du schéma ; l'application refuse de
démarrer si les entités et les tables ont divergé, au lieu d'altérer silencieusement
les tables comme le ferait `update`.

**Le tableau de bord exclut brouillons et annulations du chiffre d'affaires.** Un
brouillon n'a jamais été émis et une facture annulée ne sera jamais payée : les compter
gonflerait un chiffre que personne n'encaissera.

**« En retard » reste une propriété dérivée**, jamais un statut stocké. En faire un
statut imposerait un traitement planifié, et une facture pourrait paraître à jour
simplement parce que le batch n'a pas encore tourné.

**Un brouillon modifié conserve son numéro.** Il est déjà consommé dans la séquence ;
le réattribuer creuserait un trou dans une numérotation qui doit rester continue.

**L'authentification passe par le resource server de Spring Security**, pas par un
filtre JWT écrit à la main. Le décodage du jeton, la vérification de signature,
l'expiration et la tolérance d'horloge sont alors gérés par le framework — quatre
choses à ne pas rater soi-même. Les jetons sont signés en HS256 avec une clé
symétrique, et les rôles voyagent dans une revendication `roles` sans le préfixe
`ROLE_`, qui est une convention interne à Spring et n'a pas à fuir dans le contrat.

**Un mot de passe faux et un compte inexistant renvoient la même réponse.** Les
distinguer permettrait d'énumérer les adresses enregistrées.

**Les tests d'intégration utilisent Testcontainers**, donc un vrai PostgreSQL de la
même version majeure que la production — pas une base en mémoire dont le dialecte SQL
accepterait du code que PostgreSQL refuse.

## Tests

```bash
cd api && ./mvnw test        # 56 tests
cd web && npm run build      # vérifie que le front compile
```

### Intégration continue

Trois jobs à chaque push : les tests de l'API, le build du front, et la construction
de l'image Docker. Les deux premiers tournent en parallèle ; l'image n'est construite
que si les tests passent, puisqu'il serait inutile d'empaqueter du code cassé.

L'image n'est pas publiée : l'étape sert à détecter qu'un `Dockerfile` cassé rendrait
le déploiement impossible — un défaut qu'on découvrirait sinon au moment de mettre en
ligne.

Aucun service PostgreSQL n'est déclaré dans le workflow : Testcontainers démarre le
sien et le détruit avec le test.

56 tests : 12 unitaires sur le calcul de TVA, 44 d'intégration sur un PostgreSQL réel
lancé par Testcontainers. Les tests d'intégration s'authentifient avec un vrai jeton
obtenu via `/api/auth/login` : toute la chaîne est exercée, pas seulement les
contrôleurs.

### Si les tests d'intégration ne trouvent pas Docker

Deux causes fréquentes, indépendantes l'une de l'autre :

**Version d'API.** docker-java, embarqué dans Testcontainers, négocie encore l'API
Docker 1.32 par défaut, alors que Docker Engine 25+ annonce un minimum de 1.40 et
répond `400` à tout ce qui est plus ancien. Le message affiché — « Could not find a
valid Docker environment » — désigne à tort le socket. Le `pom.xml` fixe donc
`api.version=1.43` pour la JVM de test.

**Chemin du socket.** Sous Linux, Docker Desktop expose son socket dans
`~/.docker/desktop/docker.sock`, tandis que `/var/run/docker.sock` appartient au
groupe `docker`. Si votre utilisateur n'est pas dans ce groupe, créez
`~/.testcontainers.properties` :

```
docker.host=unix:///home/VOTRE_UTILISATEUR/.docker/desktop/docker.sock
```

Ce fichier reste hors du dépôt : il décrit une machine, pas le projet.

## Interface

Angular 20, composants standalone, signals et nouvelle syntaxe de contrôle
(`@if` / `@for`). Aucune bibliothèque de composants : les styles reposent sur des
jetons de design en `oklch`, comme côté serveur les montants reposent sur des
entiers — une seule source de vérité, déclarée une fois.

**Le jeton JWT est ajouté par un intercepteur HTTP**, et un `401` déconnecte
l'utilisateur. Un `403` ne le déconnecte pas : le jeton est valable, c'est le rôle
qui ne suffit pas, et déconnecter serait déroutant.

**Les transitions de statut proposées viennent de la même table que celle du
serveur.** L'interface ne montre donc que des actions qui seront acceptées.

**Les totaux sont recalculés pendant la saisie**, avec la règle du serveur
(arrondi une fois par taux). C'est un aperçu : le montant enregistré fait foi. Le
test de bout en bout vérifie que les deux coïncident.

**Les montants circulent en centimes entiers jusqu'à l'affichage.** Les convertir
en nombre à virgule dès la réception rouvrirait la porte aux erreurs d'arrondi que
le stockage en centimes existe pour éviter.

## Export PDF

La facture est un gabarit Thymeleaf rendu en PDF par **openhtmltopdf** : la mise en
page reste du HTML relisible, au lieu d'instructions de dessin en Java. Le choix de
bibliothèque n'est pas neutre — iText 7, souvent cité, est sous licence **AGPL**, qui
impose d'ouvrir tout projet qui l'embarque. openhtmltopdf est en LGPL.

Le document porte les mentions obligatoires d'une facture française : pénalités de
retard et indemnité forfaitaire de recouvrement de 40 € (art. L441-10 du code de
commerce). Un brouillon s'affiche avec un bandeau indiquant qu'il n'a pas valeur de
facture.

**Le test vérifie le contenu du PDF en extrayant son texte**, pas en comparant des
octets : un fichier PDF contient un horodatage et un identifiant aléatoires, donc deux
générations du même document ne sont jamais identiques bit à bit.

**Le téléchargement passe par un blob, pas par un lien direct.** L'endpoint exige
l'en-tête `Authorization`, qu'un `<a href>` n'emporterait pas — le navigateur
n'afficherait qu'un 401.

## Modèle de données

```
client ──< invoice ──< invoice_line
app_user                invoice_sequence   (compteur annuel, sans trou)
```

| Table | Rôle |
|---|---|
| `client` | Destinataires des factures |
| `invoice` | En-tête, statut, totaux **figés** à l'émission |
| `invoice_line` | Lignes de prestation, quantité, prix unitaire, taux de TVA |
| `invoice_sequence` | Compteur annuel verrouillé, garantit une numérotation continue |
| `app_user` | Comptes et rôles |

Quatre migrations Flyway : schéma, comptes, puis le jeu de démonstration.

## Architecture

```
facturo/
├── api/     Spring Boot 3.5 · PostgreSQL · Flyway · JWT · openhtmltopdf
├── web/     Angular 20 · composants standalone · signals
└── docker-compose.yml
```

**Déploiement :** base sur Neon, API conteneurisée sur Railway, front sur Vercel.
L'interface appelle des URL relatives (`/api/...`) et Vercel les réécrit vers l'API :
le navigateur ne voit qu'une seule origine, donc aucun préflight CORS et aucune URL
d'API figée dans le bundle. Changer d'hébergeur ne demande qu'une ligne.

Les étapes détaillées sont dans [DEPLOIEMENT.md](DEPLOIEMENT.md).

## Pistes suivantes

- Devis convertibles en facture
- Relance par email des factures échues
- Export comptable (FEC) et récapitulatif de TVA par période
- Pagination de la liste des factures — inutile à cette échelle, nécessaire à 10 000
