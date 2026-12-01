# Démo MC-serv (≈ 3 min)

## Juste avant de passer

```sh
cd ~/dev/heig/DAI/MC-serv
./mvnw -q clean package -DskipTests     # si le jar n'est pas à jour
./presentation/demo-live.sh
```

Le script prépare `demo/` (le jar, `forest.bmp` pour A), vérifie que le port
7000 est libre et ouvre **3 terminaux** : serveur, client A, client B. Placer
le serveur en haut et A / B côte à côte en dessous (Meta + flèches sous KDE).

Dans chaque terminal, **Entrée tape la commande suivante et l'exécute** dans
le vrai programme. `s` passe une commande, `q` arrête ce terminal. La prochaine
commande est rappelée dans le titre de la fenêtre.

Police plus grande pour le projecteur : `DEMO_FONT_SIZE=18 ./presentation/demo-live.sh`.

## Déroulé (une touche Entrée par ligne)

| # | Fenêtre | Commande tapée | À dire |
|---|---|---|---|
| 1 | serveur | `java -jar MC-serv.jar server` | « Le serveur écoute sur 7000 et logue chaque client. » |
| 2 | A | `java -jar ../MC-serv.jar client` | Bannière : « la banque est vide ». |
| 3 | B | `java -jar ../MC-serv.jar client` | Deux `Client connecte` côté serveur : plusieurs clients en même temps. |
| 4 | A | `upload forest.bmp` | « A envoie la forêt, 1,8 Mo. » |
| 5 | B | `list` | « B la voit tout de suite, sans se reconnecter : la banque est partagée. » |
| 6 | B | `mosaic forest 32 48` | La mosaïque s'ouvre : « B n'a jamais envoyé l'image ; même résultat que MC-cli. » |
| 7 | B | `split forest 3 4` | Le dossier des 12 tuiles s'ouvre. |
| 8 | B | `upload forest-mosaic.bmp forest` | ERROR 1 : nom déjà pris. |
| 9 | B | `mosaic forest 700 4` | ERROR 7 : 700 lignes pour 640 pixels de haut. |
| 10 | A | `remove unicorn` | ERROR 2 : « la connexion reste ouverte après chaque erreur ». |
| 11 | B | `list` | « Toujours connecté, l'original est intact. » |
| 12 | A | `quit` | Le serveur logue `Client deconnecte` : ressources libérées. |
| 13 | A | `ncat localhost 7000` puis `LIST`, `HELLO`, `MOSAIC forest 0 4` | « C'est du texte : on parle au serveur sans notre client. » `ERROR 8`, `ERROR 7`. |
| 14 | B | `quit` | |

En retard : passer 7, 11 ou 13 avec `s`. Fin : `Ctrl+C` dans le serveur.

## Si ça coince

- Port déjà pris : `DEMO_PORT=7001 ./presentation/demo-live.sh`.
- Une fenêtre bloquée : `q` dedans, ou la fermer ; relancer le script repart de zéro.
- Démo automatique dans un seul terminal (répétition) : `./presentation/demo.sh`.
