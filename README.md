# ProMax TV — nouvelle version (2.0)

Application Android TV : activation par code, profils, TV en direct, films, séries, guide TV, recherche,
lecteur avec secours automatique VLC, mises à jour automatiques via GitHub.

Interface noir et rouge, faite pour la télécommande. Kotlin, Jetpack Compose for TV, Media3 (ExoPlayer) et LibVLC.

---

## 1. Compiler l'APK

### Avec Android Studio
1. Ouvrir le dossier du projet dans Android Studio (version récente).
2. Copier `keystore.properties` et `promax-release.jks` (fournis à part, **jamais dans Git**) à la racine du projet.
3. Menu **Build › Generate Signed App Bundle / APK › APK › release**, ou en ligne de commande :
   ```
   ./gradlew assembleRelease -PversionName=2.0.0 -PversionCode=1
   ```
4. L'APK signé est dans `app/build/outputs/apk/release/`.

### Avec GitHub (automatique)
Une seule fois, dans le dépôt GitHub : **Settings › Secrets and variables › Actions › New repository secret**.

| Secret | Valeur |
|---|---|
| `KEYSTORE_BASE64` | contenu du fichier `promax-release.jks.base64` |
| `KEYSTORE_PASSWORD` | mot de passe dans `keystore.properties` |
| `KEY_ALIAS` | `promax` |
| `KEY_PASSWORD` | mot de passe dans `keystore.properties` |

Ensuite, pour publier une version :
```
git tag v2.0.1
git push origin v2.0.1
```
GitHub compile, signe et publie `ProMaxTV-2.0.1.apk` dans **Releases**.
On peut aussi lancer la fabrication à la main : onglet **Actions › Release APK › Run workflow**.

---

## 2. Mises à jour automatiques
- Au démarrage, l'app interroge `github.com/izicom2019/ProxMaxTv/releases/latest`.
- Si la version publiée est plus récente, une fenêtre propose **Mettre à jour** : téléchargement puis installation.
- Bouton manuel : **Paramètres › Rechercher une mise à jour**.
- ⚠️ Le dépôt (ou au moins ses Releases) doit être **public**, sinon l'app ne peut pas lire les versions.
- ⚠️ Toujours signer avec **la même clé** : sinon Android refuse la mise à jour.

Le dépôt est réglé dans `app/build.gradle.kts` (`GITHUB_REPO`).

---

## 3. Activation par code — à brancher sur l'API de l'éditeur
Tout le code concerné est dans **un seul fichier** : `data/remote/ActivationApi.kt`.

Format supposé en attendant la documentation de l'éditeur :
```
POST https://SERVEUR/api/activate
{"code":"1234567890123","mac":"00:1A:79:..","app":"promax-tv","version":"2.0.0"}

Réponse : {"status":"ok","server":"http://hote:port","username":"…","password":"…","expires":"2027-01-01"}
```
L'adresse se règle dans `app/build.gradle.kts` (`ACTIVATION_URL`).
Une fois les identifiants reçus, le catalogue est lu avec l'API **Xtream Codes** (`XtreamSource.kt`).
Si l'éditeur utilise un autre format, seuls ces deux fichiers sont à adapter.

**Mode démo** : code `0000000000000` (13 zéros) → films libres de droits et flux de test, pour essayer l'app sans abonnement.

---

## 4. Lecteur vidéo (correctif box Amlogic / Allwinner)
- ExoPlayer avec **secours décodeur** : si la puce de la box refuse la vidéo, le décodeur logiciel prend le relais.
- Si ça échoue encore, **bascule automatique sur VLC** au même endroit de la vidéo.
- Réglage permanent possible : **Paramètres › Lecteur vidéo** (Auto / ExoPlayer / VLC).
- Format d'image (Auto, 16:9, 4:3, Remplir, Zoom) mémorisé par chaîne, film ou série.
- Pistes audio, sous-titres, vitesse, épisode suivant automatique, reprise de lecture par profil.

## 5. Télécommande
| Où | Touche | Action |
|---|---|---|
| Épisodes | Haut sur le 1er | Dernier épisode |
| Épisodes | Bas sur le dernier | 1er épisode |
| Épisodes | CH+/CH-, Page, ⏪ ⏩ | ±10 épisodes |
| Lecteur | Gauche / Droite | −10 s / +10 s |
| Lecteur | ⏪ ⏩ | −30 s / +30 s |
| Lecteur | Retour | Ferme le panneau, masque les contrôles, puis quitte |
| Activation / PIN | Chiffres | Saisie directe |

## Structure
```
app/src/main/java/com/izicom/promax/
  data/      modèles, activation, Xtream, démo, stockage local (profils, reprise, favoris)
  player/    ExoEngine (Media3), VlcEngine (LibVLC)
  update/    Updater (GitHub Releases)
  ui/        thème, composants, écrans
```
