# MC-serv

Banque partagée de tuiles BMP, hébergée sur un serveur TCP et utilisée par
plusieurs clients en même temps. Un client peut lister, envoyer, télécharger
et supprimer des tuiles, et demander au serveur une mosaïque d'une image
construite avec les tuiles de la banque.

Le protocole est décrit dans [`docs/protocol.md`](docs/protocol.md).

## Compiler

Java 25 est nécessaire (le wrapper Maven est fourni).

```sh
./mvnw package
```

Produit `target/MC-serv.jar`. Les tests se lancent avec `./mvnw test`.

## Lancer en local

Le plus simple pour essayer : un serveur et un ou plusieurs clients sur la
même machine.

### Avec Java

Après `./mvnw package`, dans un premier terminal :

```sh
java -jar target/MC-serv.jar server            # écoute sur le port 7000
```

Puis dans un ou plusieurs autres terminaux :

```sh
java -jar target/MC-serv.jar client            # se connecte à localhost:7000
```

Chaque client voit la même banque : une tuile envoyée par l'un apparaît
immédiatement dans le `list` des autres. `Ctrl+C` arrête le serveur ; la
banque est en mémoire et repart vide au prochain lancement.

### Avec Docker

Sans Java installé, avec l'image publiée :

```sh
docker network create mc-serv

# Serveur (en arrière-plan)
docker run -d --name mc-serv --network mc-serv -p 7000:7000 \
  ghcr.io/nicolasreymond/mc-serv:latest

# Client (le dossier courant est monté dans data/)
docker run --rm -it --network mc-serv -v "$PWD:/app/data:Z" \
  ghcr.io/nicolasreymond/mc-serv:latest client -H mc-serv
```

Dans le client, les fichiers se donnent relativement à `data/`
(`upload data/forest.bmp`). Le suffixe `:Z` est nécessaire avec SELinux
(Fedora) ; ailleurs il est sans effet. Un client lancé avec Java peut aussi se
connecter à ce serveur : `java -jar target/MC-serv.jar client`.

Pour tester une version locale non publiée, construire l'image puis
remplacer `ghcr.io/nicolasreymond/mc-serv:latest` par `mc-serv` :

```sh
docker build -t mc-serv .
```

Arrêter et nettoyer :

```sh
docker rm -f mc-serv && docker network rm mc-serv
```

## Serveur

```sh
java -jar target/MC-serv.jar server [-p <port>]
```

| Option | Défaut | Rôle |
|---|---|---|
| `-p`, `--port` | `7000` | port d'écoute (toutes les interfaces) |

Chaque client est servi par son propre thread virtuel ; la banque est
partagée entre tous les clients et gardée en mémoire. Les fichiers envoyés
sont limités à 20 MB.

## Client

```sh
java -jar target/MC-serv.jar client [-H <hôte>] [-p <port>]
```

| Option | Défaut | Rôle |
|---|---|---|
| `-H`, `--host` | `localhost` | adresse du serveur |
| `-p`, `--port` | `7000` | port du serveur |

Le client ouvre un shell interactif :

| Commande | Effet |
|---|---|
| `list` | affiche les tuiles de la banque |
| `upload <fichier.bmp> [nom]` | envoie une tuile (nom par défaut : nom du fichier sans extension) |
| `download <nom> [fichier.bmp]` | télécharge une tuile (fichier par défaut : `<nom>.bmp`) |
| `remove <nom>` | supprime une tuile |
| `mosaic <cols> <rows> <cible.bmp> <sortie.bmp>` | construit une mosaïque de l'image cible |
| `help` | affiche l'aide |
| `quit` | ferme la connexion |

Un nom de tuile ne contient ni espace, ni `/`, ni `\`, ni `.` ; les fichiers
envoyés sont limités à 20 MB. Le client le vérifie avant d'envoyer.

Exemple de session :

```text
$ java -jar target/MC-serv.jar client -H 10.0.0.5
Connecte a 10.0.0.5:7000. Tapez 'help' pour l'aide.
> upload examples/banque/forest.bmp
Tuile 'forest' envoyee.
> list
1 tuile(s) dans la banque
  forest  400x300
> mosaic 20 15 photo.bmp mosaique.bmp
Mosaique 20x15 enregistree dans mosaique.bmp.
> remove unicorn
Erreur : aucune tuile de ce nom dans la banque.
> quit
```

Une erreur du serveur ou un fichier local introuvable affiche un message et
le shell continue ; seule une connexion perdue l'arrête.

### Avec Docker

```sh
docker run --rm -it -v "$PWD:/app/data" ghcr.io/nicolasreymond/mc-serv:latest \
  client -H <hôte>
```

Le dossier courant est monté dans `data/` : les chemins se donnent alors
relativement à ce dossier (`upload data/forest.bmp`).

## Workflow Git

```
feat/* ──PR──▶ dev ──PR──▶ main
```

- **`main`** : versions stables. Chaque push publie l'image Docker sur GHCR
  (`.github/workflows/docker-publish.yml`).
- **`dev`** : branche d'intégration. Toutes les branches de travail partent
  de `dev` et y reviennent par pull request.
- **Branches de travail** : `feat/…`, `fix/…`, `docs/…`, `chore/…`, créées
  depuis `dev`.

`main` et `dev` sont protégées : pas de push direct, une pull request avec
au moins une approbation est obligatoire. Pour livrer une version, on ouvre
une PR `dev → main`.
