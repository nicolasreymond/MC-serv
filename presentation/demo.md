# Démo MC-serv (≈ 3 min)

Plus simple : `./presentation/demo.sh` enchaîne la démo avec le jar
(serveur + 2 clients connectés en permanence, erreurs, ncat, 8 clients en
concurrence) ; version courte par défaut, `DEMO_FULL=1` pour toutes les étapes. Entrée lance la commande suivante, `s` la passe, `q` arrête ;
les images s'ouvrent toutes seules. La version Docker ci-dessous reste utile
pour montrer l'image GHCR.

Trois terminaux côte à côte, police grande (Ctrl + plusieurs fois).
Avant de passer : tout préparer (étape 0), vider l'écran (`clear`).

## 0. Préparation (avant le créneau)

```sh
cd ~/dev/heig/DAI/MC-serv
mkdir -p /tmp/demo-a /tmp/demo-b
cp examples/images/forest.bmp /tmp/demo-a/
docker pull ghcr.io/nicolasreymond/mc-serv:latest   # pré-télécharger (pas de Wi-Fi sûr)
docker network create mc-serv
docker rm -f mc-serv 2>/dev/null
```

Vérifier que l'image publiée démarre (`docker run --rm ghcr.io/nicolasreymond/mc-serv:latest --help`).
Si elle ne marche pas : `docker build -t mc-serv .`
et remplacer `ghcr.io/nicolasreymond/mc-serv:latest` par `mc-serv` partout.

Plan B sans Docker : `./mvnw clean package` puis
`java -jar target/MC-serv.jar server` et `java -jar target/MC-serv.jar client`.

## 1. Serveur (terminal du milieu)

```sh
docker run --rm -it --name mc-serv --network mc-serv -p 7000:7000 \
  ghcr.io/nicolasreymond/mc-serv:latest
```

À dire : « le serveur écoute sur 7000, il logge chaque connexion ».

## 2. Deux clients (gauche = A, droite = B)

```sh
# A
cd /tmp/demo-a
docker run --rm -it --network mc-serv -v "$PWD:/app/data:Z" \
  ghcr.io/nicolasreymond/mc-serv:latest client -H mc-serv
# B
cd /tmp/demo-b
docker run --rm -it --network mc-serv -v "$PWD:/app/data:Z" \
  ghcr.io/nicolasreymond/mc-serv:latest client -H mc-serv
```

Montrer les deux lignes `[Serveur] Client connecte` côté serveur → plusieurs clients en même temps.

## 3. Banque partagée

| Où | Commande | Résultat attendu |
|---|---|---|
| A | `upload data/forest.bmp` | `Image 'forest' envoyee.` |
| B | `list` | `1 image(s) dans la banque` / `forest  960x640` |

À dire : « B voit l'image de A sans se reconnecter ».

## 4. Transformations (B)

| Commande | Résultat attendu |
|---|---|
| `mosaic forest 32 48 data/forest-mosaic.bmp` | `Mosaique 32x48 de 'forest' enregistree dans data/forest-mosaic.bmp.` |
| `split forest 3 4 data/tuiles` | `12 tuile(s) de 'forest' enregistree(s) dans data/tuiles.` |

Ouvrir le résultat dans un autre terminal / le gestionnaire de fichiers :
`xdg-open /tmp/demo-b/forest-mosaic.bmp` et le dossier `/tmp/demo-b/tuiles`.
À dire : « B n'a jamais envoyé l'image ; même résultat qu'avec MC-cli, octet pour octet ».

## 5. Erreurs (critère : montrer un cas d'erreur)

| Où | Commande | Résultat attendu | Code |
|---|---|---|---|
| B | `upload data/forest-mosaic.bmp forest` | `Erreur : une image porte deja ce nom.` | ERROR 1 |
| B | `mosaic forest 700 4` | `Erreur : grille invalide (plus de cases que de pixels, ou trop de tuiles).` | ERROR 7 |
| A | `remove unicorn` | `Erreur : aucune image de ce nom dans la banque.` | ERROR 2 |
| A | `foo` | `Erreur : commande inconnue 'foo' (tapez 'help')` | (vérifié côté client) |

À dire : « après chaque erreur, le client continue sur la même connexion ».

## 6. Le protocole à nu, avec ncat (terminal du milieu ou un 4e)

```sh
ncat localhost 7000
LIST
HELLO
MOSAIC forest 0 4
```

Réponses : `OK 1` / `forest 960x640`, puis `ERROR 8`, puis `ERROR 7`. `Ctrl+C` pour quitter.
À dire : « c'est du texte : on peut parler au serveur à la main ».

## 7. Fin

Dans A et B : `quit` → le serveur logge `[Serveur] Client deconnecte` (ressources libérées).
`Ctrl+C` sur le serveur.

Nettoyage : `docker network rm mc-serv; rm -rf /tmp/demo-a /tmp/demo-b`
