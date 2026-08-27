# Mise en ligne

Trois briques : la base, l'API, le front.

L'interface appelle l'API sur des URL **relatives** (`/api/...`). En développement le
proxy du serveur Angular s'en charge ; en production c'est une réécriture Vercel. Dans
les deux cas le navigateur ne voit qu'une seule origine, donc **aucun préflight CORS**
et aucune URL d'API à recompiler dans le bundle.

## 1. Base de données — Neon

Créez un projet, puis relevez l'hôte, la base, l'utilisateur et le mot de passe.

L'API attend une URL **JDBC**, pas la chaîne `postgresql://` que Neon affiche :

```
DATABASE_URL=jdbc:postgresql://ep-xxx.eu-central-1.aws.neon.tech/neondb?sslmode=require
DATABASE_USER=neondb_owner
DATABASE_PASSWORD=…
```

C'est l'erreur la plus courante : coller la chaîne Neon telle quelle échoue, parce que
le pilote JDBC ne reconnaît pas le schéma `postgresql://`.

Flyway applique les migrations au premier démarrage — rien à exécuter à la main.

## 2. API — Railway ou Render

Le dépôt contient un `Dockerfile` (`api/Dockerfile`) ; les deux plateformes le
détectent seules. Pointez la racine du service sur le dossier `api/`.

Variables d'environnement :

| Variable | Valeur |
|---|---|
| `DATABASE_URL` | URL JDBC ci-dessus |
| `DATABASE_USER` | utilisateur Neon |
| `DATABASE_PASSWORD` | mot de passe Neon |
| `JWT_SECRET` | `openssl rand -base64 33` — un secret neuf |
| `FACTURO_CORS_ALLOWED_ORIGINS` | l'URL de votre front Vercel, par ex. `https://facturo-gilt.vercel.app` |

**Pourquoi cette dernière variable est nécessaire malgré la réécriture.** Le navigateur
considère bien l'appel comme same-origin — il ne fait aucun préflight. Mais Vercel
transmet l'en-tête `Origin` à Railway, et Spring Security compare cette origine à sa
liste d'autorisations. Sans la variable, la liste vaut `http://localhost:4200` et
l'API répond **403** à tout appel venant du navigateur, alors qu'un `curl` (qui
n'envoie pas d'`Origin`) passe sans problème. C'est un écart déroutant si l'on ne teste
qu'en ligne de commande.

**Ne définissez pas `SERVER_PORT`.** L'application lit `PORT`, que Railway, Render et
Fly imposent d'eux-mêmes. Par liaison relâchée, Spring traite `SERVER_PORT` comme la
propriété `server.port` : la définir figerait le port et l'hébergeur ne verrait jamais
l'application répondre.

Notez l'URL publique obtenue, par exemple `https://facturo-api.up.railway.app`.

## 3. Front — Vercel

La réécriture pointe déjà sur l'API déployée (`https://facturo.up.railway.app`).
Si vous changez d'hébergeur, c'est la seule ligne à modifier dans `web/vercel.json`.

Importez le dépôt sur Vercel en pointant la racine sur `web/`. Vercel reconnaît
Angular et publie `dist/web/browser`.

## 4. Vérification

```bash
curl -s -o /dev/null -w "%{http_code}\n" https://VOTRE-FRONT.vercel.app/
curl -s -X POST https://VOTRE-FRONT.vercel.app/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@facturo.dev","password":"demo1234"}'
```

Le second appel doit renvoyer un jeton : il prouve que la réécriture atteint l'API et
que l'API atteint la base.

## Réveil à froid

Les offres gratuites mettent le conteneur en veille après inactivité. Le premier
chargement peut demander 20 à 30 secondes, le temps que la JVM redémarre — c'est plus
long qu'un projet Node. Bon à savoir si un recruteur ouvre le lien et le trouve lent.

## Comptes de démonstration

Créés par la migration `V2` : `admin@facturo.dev` et `user@facturo.dev`, mot de passe
`demo1234`.
