# Smart AdBlock — Android Kotlin MVP

Application Android de filtrage DNS local, sans root, basée sur `VpnService`.

## Fonctionnalités du socle
- VPN local Android avec consentement système.
- Requêtes DNS IPv4/UDP dirigées vers l'interface VPN.
- Filtrage par domaines publicitaires connus et liste personnalisée en mémoire.
- Transmission des requêtes autorisées à Cloudflare DNS (1.1.1.1).
- Journal local Room, sans suppression automatique.
- Interface Compose pour démarrer/arrêter, consulter les événements et gérer une liste personnalisée.

## Ouvrir et compiler
1. Installer Android Studio (version récente) et Android SDK 35.
2. Ouvrir le dossier `SmartAdBlock`.
3. Laisser Gradle synchroniser les dépendances.
4. Connecter le Samsung Galaxy S25 en mode développeur / débogage USB.
5. Lancer la configuration `app`.

## Limites connues de ce MVP
- Prototype technique : tester sur appareil secondaire avant usage quotidien.
- IPv4 + UDP DNS uniquement. Pas de DNS-over-HTTPS, DNS-over-TLS, DNS-over-QUIC, DNS TCP, IPv6 ni analyse TLS.
- Les publicités servies depuis le même domaine que le contenu ne peuvent pas être distinguées de façon fiable par DNS.
- Les domaines personnalisés sont actuellement en mémoire et sont perdus au redémarrage de l'application.
- L'écran affiche les 500 événements les plus récents, mais la base conserve les anciens enregistrements jusqu'à effacement manuel.
- L'historique « illimité » dépend de l'espace libre du téléphone et peut grossir indéfiniment.
- Le prototype ne route que le DNS virtuel, pas tout le trafic Internet. Les autres paquets ne sont pas traités par le VPN.
- Une base de blocage de production nécessite des listes maintenues, des règles d'exception et une meilleure gestion des faux positifs.

## Architecture
- `MainActivity.kt`: UI Compose et demande de permission VPN.
- `vpn/AdBlockVpnService.kt`: service VPN, lecture TUN, filtrage et transfert DNS.
- `vpn/DnsPacket.kt`: décodage DNS et construction des réponses IPv4/UDP.
- `data/`: Room database et DAO pour l'historique.

## Sécurité et confidentialité
Le journal est stocké localement. Les requêtes DNS autorisées sont envoyées à Cloudflare (`1.1.1.1`), qui voit les domaines demandés. Pour une version plus privée, prévoir un résolveur choisi par l'utilisateur et une option DNS chiffrée.


## Générer automatiquement un APK avec GitHub Actions
1. Créer un dépôt GitHub et y envoyer le contenu de ce dossier.
2. Ouvrir l'onglet **Actions** du dépôt.
3. Lancer **Build Smart AdBlock APK** (ou attendre la compilation après un push sur `main`/`master`).
4. Ouvrir l'exécution terminée et télécharger l'artifact `SmartAdBlock-debug-apk`.
5. Extraire `app-debug.apk`, puis l'installer sur le téléphone.

L'APK debug est destiné aux tests. Ce workflow ne produit pas un APK Play Store signé.
"# smart-adblock" 
