# Couch Games

Des jeux de canapé : la télé affiche la partie, chaque téléphone sert de manette.

## Le petit bac

De 2 à 10 joueurs, sur le même Wi-Fi que la télé. On scanne le QR code, on choisit son prénom, et c'est parti.

1. Une lettre est tirée au sort (jamais deux fois la même dans une partie).
2. Chacun remplit ses catégories sur son téléphone. Le premier qui a tout rempli crie stop : les autres ont encore 10 secondes. Tout le monde est bloqué ? Si chacun appuie sur « Je suis bloqué », la manche s'arrête.
3. La télé montre les réponses. On conteste depuis son téléphone : une réponse est refusée si plus de la moitié des autres joueurs la contestent.
4. Mot unique : 10 points. Doublon : 5 points. Vide, refusé ou mauvaise lettre : 0.

Le premier joueur arrivé est l'hôte : il règle les manches, le temps et les catégories. Le bouton OK de la télécommande fait aussi avancer la partie.

Chaque partie terminée compte dans le classement général, gardé sur la télé d'une soirée à l'autre et trié par victoires, puis par points. Les prénoms déjà connus sont proposés à la connexion.

### Jouer sur PC

Il faut un JDK 17 ou plus.

    ./gradlew :server:run

Ouvre ensuite l'adresse « Télé » affichée, et scanne le QR code.

### Installer sur Fire Stick

Le plus simple : ouvre l'appli Downloader et entre l'adresse de l'APK, `https://github.com/ykaabar/Couch-Games/raw/main/dist/petit-bac.apk`.

Pour le fabriquer toi-même :

Il faut le SDK Android (`ANDROID_HOME`, ou `sdk.dir` dans `local.properties`).

    ./gradlew :app:assembleDebug
    adb connect <ip-du-fire-stick>
    adb install -r app/build/outputs/apk/debug/app-debug.apk

Si l'installation est refusée pour cause de signature différente, désinstalle d'abord l'ancienne version. Attention, ça efface le classement général. Pour l'éviter, signe toujours avec la même clé (`~/.android/debug.keystore`).

### Tests

    ./gradlew test

## Licences

Polices Andika et Playpen Sans, sous SIL Open Font License (textes dans `server/src/main/resources/web/fonts`).
