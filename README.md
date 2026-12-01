# MC-serv

Banque partagée d'images BMP, hébergée sur un serveur TCP et utilisée par
plusieurs clients en même temps. Un client peut lister, envoyer, télécharger
et supprimer des images, et demander au serveur une version transformée
d'une image de la banque : sa mosaïque (« pixel art ») ou son découpage en
tuiles. Les transformations sont celles de MC-cli (PW1) et donnent
exactement le même résultat.

Le protocole est décrit dans [`docs/protocol.md`](docs/protocol.md).

## Compiler

Java 25 est nécessaire (le wrapper Maven est fourni).

```sh
git clone https://github.com/nicolasreymond/MC-serv.git
cd MC-serv
./mvnw clean package
```

Produit `target/MC-serv.jar`. Les tests se lancent avec `./mvnw test`.

### Dépendances

| Dépendance | Rôle |
|---|---|
| [picocli](https://picocli.info) | sous-commandes `server` / `client` et leurs options |
| [JUnit 5](https://junit.org/junit5/) | tests (`./mvnw test`) |

Le réseau n'utilise que les classes Java du cours (`java.net.Socket`,
`ServerSocket`, `java.io`) ; le traitement BMP est fait à la main, sans
bibliothèque d'image (repris de MC-cli).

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

Chaque client voit la même banque : une image envoyée par l'un apparaît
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

### Publier l'image sur GitHub Container Registry

Chaque push sur `main` publie l'image automatiquement
(`.github/workflows/docker-publish.yml`, amd64 et arm64). Pour la publier
à la main, avec un token GitHub (classic) qui a le droit `write:packages` :

```sh
docker build -t mc-serv .
echo <token> | docker login ghcr.io -u <utilisateur-github> --password-stdin
docker tag mc-serv ghcr.io/nicolasreymond/mc-serv:latest
docker push ghcr.io/nicolasreymond/mc-serv:latest
```

Le paquet est public : `docker pull ghcr.io/nicolasreymond/mc-serv:latest`
fonctionne sans compte.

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
| `list` | affiche les images de la banque |
| `upload <fichier.bmp> [nom]` | envoie une image (nom par défaut : nom du fichier sans extension) |
| `download <nom> [fichier.bmp]` | télécharge une image (fichier par défaut : `<nom>.bmp`) |
| `remove <nom>` | supprime une image |
| `mosaic <nom> <rows> <cols> [sortie.bmp]` | version « pixel art » de l'image : chaque case de la grille prend sa couleur moyenne (défaut : `<nom>-mosaic.bmp`) |
| `split <nom> <rows> <cols> [dossier]` | découpe l'image en tuiles `<row>_<col>_<nom>.bmp` (défaut : `<nom>-tiles/`) |
| `help` | affiche l'aide |
| `quit` | ferme la connexion |

La grille s'écrit `<rows> <cols>` (lignes puis colonnes), comme `-r`/`-c`
dans MC-cli ; les pixels qui dépassent sur les bords droit et bas sont
ignorés. L'image de la banque n'est jamais modifiée : on peut demander
autant de versions que l'on veut sans la renvoyer.

Un nom d'image ne contient ni espace, ni `/`, ni `\`, ni `.` ; les fichiers
envoyés sont limités à 20 MB. Le client le vérifie avant d'envoyer.

Exemple de session :

```text
$ java -jar target/MC-serv.jar client -H 10.0.0.5
  __  __   ____
 |  \/  | / ___|        ___   ___  _ __ __   __
 | |\/| || |     _____ / __| / _ \| '__|\ \ / /
 | |  | || |___ |_____|\__ \|  __/| |    \ V /
 |_|  |_| \____|       |___/ \___||_|     \_/

  Banque d'images partagee : mosaiques et decoupages a la demande.

  Connecte a 10.0.0.5:7000 - la banque est vide, commencez par 'upload <fichier.bmp>'.
  Tapez 'help' pour la liste des commandes, 'quit' pour sortir.

> upload forest.bmp
Image 'forest' envoyee.
> list
1 image(s) dans la banque
  forest  960x640
> mosaic forest 32 48
Mosaique 32x48 de 'forest' enregistree dans forest-mosaic.bmp.
> split forest 3 4
12 tuile(s) de 'forest' enregistree(s) dans forest-tiles.
> remove unicorn
Erreur : aucune image de ce nom dans la banque.
> quit
```

Le serveur accepte les BMP 24 bits non compressés (comme MC-cli). Pour en
obtenir un à partir d'une autre image, par exemple avec ImageMagick :
`magick photo.jpg -type TrueColor BMP3:photo.bmp`.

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

## Sources

- **MC-cli (PW1)**, notre travail pratique précédent : lecture/écriture BMP
  (`BmpImage`) et algorithmes de mosaïque et de découpage, repris côté
  serveur.
- **Cours DAI** : le protocole SMS (modèle de la spécification et du
  découpage en lignes) et les exemples TCP et de concurrence.
- **IA** : nous avons utilisé Claude (Anthropic), via Claude Code :
  - comme assistant de développement et relecteur pour le client
    (`TileClient`, `ClientCommand`) ;
  - pour écrire une partie serveur des commandes `MOSAIC`/`SPLIT` ;
  - pour le travail fait en bonus : l'image Docker multi-architecture
    (amd64 et arm64) et sa publication automatique sur GHCR avec GitHub
    Actions ;
  - pour relire la spécification et le README.

  Tout le code généré a été relu, testé et compris par l'équipe, qui en
  reste responsable.
