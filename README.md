# MC-serv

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
