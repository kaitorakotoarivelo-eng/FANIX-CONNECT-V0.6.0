# FANIX CONNECT — V0.6.0

Application Android qui relie plusieurs téléphones sur le même Wi-Fi, **sans Internet**, sans compte et sans serveur.
Chaque téléphone est à la fois hôte et client : aucun n'est le « serveur ».

## Ce que contient cette version

**Connexion (V0.1)**
- Détection automatique (NSD / DNS-SD), connexion TCP chiffrée AES-256-GCM, protégée par un **code famille** (4 à 8 chiffres).
- Voyants : vert = vérifié (PING/PONG réussi), rouge = absent, orange = connexion en cours, cyan animé = recherche.
- Rupture détectée en 9 secondes maximum, reconnexion automatique.

**Messagerie (V0.2)** — onglet Discussions
- Discussions privées et de groupe, historique local (SQLite), accusés d'envoi ✓, de réception ✓✓ et de lecture (✓✓ bleu).
- Les messages écrits hors ligne partent à la reconnexion.

**Fichiers et vocaux (V0.3)**
- Photos, vidéos, fichiers : envoi direct avec barre de progression. Ouverture avec l'application de votre choix.
- Messages vocaux : maintenez le bouton micro, relâchez pour envoyer.

**Appels (V0.4 et V0.5)**
- Appel audio et appel vidéo (caméra avant, image légère adaptée au Wi-Fi local). Micro coupé, haut-parleur, sonnerie.
- Talkie-walkie : maintenez le bouton de l'Accueil, tous les téléphones connectés vous entendent.

**Sécurité de la famille**
- Alerte famille : fait sonner tous les téléphones connectés (même en silencieux) jusqu'à confirmation ; vous voyez qui a confirmé.

**Sans routeur (V0.6)**
- Partage de connexion : activez le point d'accès d'un téléphone, connectez les autres dessus, FANIX CONNECT les relie.
- Wi-Fi Direct : bouton dans l'onglet Appareils.

**Fiabilité et confort**
- Plan B de découverte : **Scanner le réseau** et **Ajouter par IP** (l'IP s'affiche dans l'onglet Réseau).
- Les téléphones déjà vus restent affichés en rouge après un redémarrage.
- Demande d'ignorer l'optimisation batterie (Réglages).
- Diagnostic automatique et **journal** à copier/partager (onglet Réseau).
- Widget d'écran d'accueil et tuile rapide « Qui est connecté ? ».
- Sons de connexion, icône retravaillée, langues : Français, English, Malagasy (traduction malagasy à faire relire).

## Mettre à jour l'APK avec GitHub

1. Décompressez le ZIP. Dans votre dépôt GitHub : **Add file → Upload files**, glissez **tout le contenu** du dossier `FanixConnect` (y compris `app` et `.github`), puis **Commit changes**. Les fichiers existants sont remplacés.
2. Onglet **Actions** : attendez la coche verte (5 à 10 minutes), ouvrez la ligne, téléchargez **FanixConnect-APK** en bas.
3. **Première fois seulement** : désinstallez l'ancienne version V0.1 avant d'installer celle-ci (la clé de signature est maintenant fixe, les prochaines mises à jour s'installeront par-dessus sans désinstaller).

Si la ligne devient rouge : ouvrez l'étape en erreur, copiez le message rouge et envoyez-le à Claude.

## Permissions demandées (et pourquoi)

| Permission | Usage |
|---|---|
| Internet / Wi-Fi / Réseau | Communiquer sur le réseau local (aucune donnée n'est envoyée sur Internet) |
| Micro | Appels, talkie-walkie, messages vocaux |
| Caméra | Appels vidéo |
| Notifications | Messages, appels, alerte famille |
| Appareils Wi-Fi à proximité / Localisation (Android ≤ 12) | Wi-Fi Direct uniquement |
| Ignorer l'optimisation batterie | Rester connecté en arrière-plan |

## Tests à faire sur de vrais téléphones

Rien n'a encore été testé sur du matériel réel. Cochez au fur et à mesure :

- [ ] A détecte B, B détecte A, trois téléphones simultanément
- [ ] Internet coupé sur le routeur, Wi-Fi actif : la connexion fonctionne
- [ ] Un téléphone éteint passe au rouge, puis se reconnecte tout seul
- [ ] Message texte privé, accusés ✓ ✓✓, lecture
- [ ] Message hors ligne délivré à la reconnexion
- [ ] Groupe : création, message reçu par tous
- [ ] Photo, vidéo, fichier de plusieurs Mo
- [ ] Message vocal
- [ ] Appel audio, appel vidéo, micro coupé, haut-parleur
- [ ] Talkie-walkie
- [ ] Alerte famille et confirmation
- [ ] Partage de connexion sans routeur
- [ ] Wi-Fi Direct
- [ ] Scanner le réseau / Ajouter par IP
- [ ] Widget et tuile rapide
- [ ] Un mauvais code famille est refusé (compteur dans Réseau)

## Limites connues

- Les groupes livrent les messages aux membres connectés ; un membre hors ligne ne reçoit pas les anciens messages du groupe.
- La vidéo est volontairement légère (petite image, quelques images par seconde).
- Le widget se met à jour quand le nombre de connectés change ; la tuile quand on ouvre le panneau rapide.
- Sur certains téléphones (Xiaomi, Huawei, Samsung), il faut aussi autoriser « démarrage automatique » et « pas de restriction batterie » dans les réglages Android.
- Wi-Fi Direct dépend beaucoup du modèle de téléphone.

## Structure

```
app/src/main/java/com/fanix/connect/
├── MainActivity.kt, FanixApp.kt
├── core/       Prefs, Crypto, NetInfo, Db (historique), Journal, Sounds, Notifier
├── services/   ConnectionManager (découverte, TCP, scan), MessageCenter, Realtime (appels + alerte),
│               AudioEngine, DirectManager (Wi-Fi Direct), FanixService, FanixWidget, FanixTileService
└── ui/         Theme, I18n (langues), Components (radar, voyants), Screens, ChatScreens, CallUi, Media
```
Technique : Kotlin, Jetpack Compose, CameraX, Android 8.0 minimum, APK signé avec une clé fixe fournie dans le projet.
