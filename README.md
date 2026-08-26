# Facturo — facturation pour petite structure

Gérer ses clients, émettre des factures avec calcul automatique de la TVA, et suivre
lesquelles sont payées.

Spring Boot 3.5 · PostgreSQL · Flyway · Angular

> **État :** fondations en place — schéma, migrations et calcul de TVA testé.
> L'API REST et le front Angular sont en cours.

## Démarrage

Prérequis : JDK 17, Maven (le wrapper `./mvnw` suffit), Docker.

```bash
docker compose up -d          # PostgreSQL sur le port 5434
cd api && ./mvnw spring-boot:run
```

L'API écoute sur http://localhost:8080. Flyway applique les migrations au démarrage.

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
cd api && ./mvnw test
```

36 tests : 12 unitaires sur le calcul de TVA, 24 d'intégration sur un PostgreSQL réel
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

## Modèle de données

```
client ──< invoice ──< invoice_line
app_user                invoice_sequence   (compteur annuel)
```

## Reste à faire

- [x] API REST : clients, factures, lignes
- [x] Authentification JWT, rôles ADMIN / USER
- [ ] Cycle de vie : brouillon → envoyée → payée, détection des retards
- [ ] Export PDF
- [ ] Front Angular
- [ ] CI GitHub Actions
