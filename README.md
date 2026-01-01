# TP 27 - Test de charge & Observabilité

## Concurrence + Verrou DB + Resilience4j + Actuator Metrics

### Description

Ce TP permet de vérifier :
- Des emprunts concurrents arrivent sur 3 instances (8081/8083/8084)
- Le verrou DB empêche le stock de devenir négatif
- Quand pricing-service tombe, book-service continue grâce au fallback
- Les métriques Actuator confirment que Retry et CircuitBreaker se déclenchent

### Prérequis

- Docker et Docker Compose installés
- Bash (pour Linux/Mac) ou PowerShell (pour Windows)

### Démarrage

1. Démarrer le stack Docker :
```bash
docker compose up -d --build
```

2. Vérifier que tous les services sont UP :
```bash
curl -s http://localhost:8082/actuator/health
curl -s http://localhost:8081/actuator/health
curl -s http://localhost:8083/actuator/health
curl -s http://localhost:8084/actuator/health
```

Chaque commande doit renvoyer `"status":"UP"`.

![Vérification des services](images/cap1.png)

### Partie A — Préparer le terrain (données de test)

#### Étape A1 — Créer un livre avec stock connu

```bash
curl -X POST http://localhost:8081/api/books \
  -H "Content-Type: application/json" \
  -d '{"title":"TP-Concurrency","author":"Demo","stock":10}'
```

#### Étape A2 — Récupérer l'ID du livre

```bash
curl -s http://localhost:8081/api/books
```

Repérer l'`id` du livre "TP-Concurrency". **Notez cet ID** (exemple : `1` ou `2`).

![Création du livre et récupération de l'ID](images/cap2.png)

**⚠️ Important** : Remplacez `BOOK_ID` dans les commandes suivantes par l'ID réel que vous avez noté.

### Partie B — Étape "sanity check" : 1 emprunt simple

**Remplacez `1` par l'ID réel de votre livre** :

```bash
curl -X POST http://localhost:8081/api/books/1/borrow
```

Attendu : Réponse 200 avec JSON contenant `stockLeft` décrémenté et `price > 0`.

![Test d'emprunt simple](images/cap3.png)

### Partie C — Test de charge : 50 emprunts en parallèle (Bash)

#### Étape C1 — Rendre le script exécutable

```bash
chmod +x loadtest.sh
```

#### Étape C2 — Lancer le test

**Remplacez `1` par l'ID réel de votre livre** :

```bash
./loadtest.sh 1 50
```

Résultats attendus (si stock initial = 10 et requests = 50) :
- Success (200) ≈ 10
- Conflict (409) ≈ 40
- Other ≈ 0

![Résultats du test de charge](images/cap4.png)

### Partie D — Test de charge Windows (PowerShell)

**Remplacez `1` par l'ID réel de votre livre** :

```powershell
.\loadtest.ps1 -BookId 1 -Requests 50
```

![Test de charge avec PowerShell](images/cap5.png)

### Partie E — Vérifier "Stock jamais négatif" (preuve de verrou DB)

```bash
curl -s http://localhost:8081/api/books
```

Attendu : le livre TP-Concurrency a `stock = 0` (jamais stock < 0).

![Vérification du stock - jamais négatif](images/cap6.png)

### Partie F — Résilience en charge : pricing down → fallback

#### Étape F1 — Stop pricing-service

```bash
docker compose stop pricing-service
```

![Arrêt du pricing-service](images/cap7.png)

#### Étape F2 — Créer un nouveau livre avec stock 10

**Important** : Créez un NOUVEAU livre (pas celui déjà utilisé) pour avoir du stock disponible :

```bash
curl -X POST http://localhost:8081/api/books \
  -H "Content-Type: application/json" \
  -d '{"title":"TP-Fallback","author":"Demo","stock":10}'
```

Récupérer l'ID du nouveau livre :
```bash
curl -s http://localhost:8081/api/books
```

**Notez l'ID du livre "TP-Fallback"** (exemple : `3` ou `4`).

![Création du livre TP-Fallback](images/cap8.png)

#### Étape F3 — Relancer le test de charge (30 requêtes)

**Remplacez `3` par l'ID réel du livre "TP-Fallback" que vous venez de créer** :

```bash
./loadtest.sh 3 30
```

Attendu :
- succès ≈ 10 (emprunts réussis)
- conflits ≈ 20 (stock épuisé - normal)
- dans les succès, `price` doit être `0.0` (fallback car pricing-service est down)

![Test de charge avec pricing-service arrêté](images/cap9.png)

**Vérifier le fallback** : Consultez le fichier `success.txt` dans le dossier temporaire affiché. Les réponses JSON doivent contenir `"price":0.0`.

Exemple de vérification :
```bash
cat /tmp/tmp.XXXXXX/success.txt | grep -o '"price":[0-9.]*'
```

Tous les prix doivent être `"price":0.0`.

![Vérification du fallback - prix à 0.0](images/cap10.png)

#### Étape F4 — Relancer pricing-service

```bash
docker compose start pricing-service
```

![Relance du pricing-service](images/cap11.png)

### Partie G — Observabilité : Actuator Metrics (Retry + CircuitBreaker)

#### Étape G1 — Vérifier l'exposition des métriques

```bash
curl -s http://localhost:8081/actuator/metrics
```

![Liste des métriques Actuator](images/cap12.png)

#### Étape G2 — Trouver les métriques Resilience4j

**Linux/Mac :**
```bash
curl -s http://localhost:8081/actuator/metrics | grep -i resilience
```

**Windows PowerShell :**
```powershell
(Invoke-RestMethod http://localhost:8081/actuator/metrics).names | Select-String -Pattern "resilience"
```

![Métriques Resilience4j](images/cap13.png)

#### Étape G3 — Consulter les métriques spécifiques

Exemples de métriques à consulter :
- `resilience4j.circuitbreaker.calls` : nombre d'appels
- `resilience4j.circuitbreaker.state` : état du circuit breaker (0=CLOSED, 1=OPEN, 2=HALF_OPEN)
- `resilience4j.retry.calls` : nombre de tentatives de retry

![Métriques CircuitBreaker](images/cap14.png)

![Métriques Retry](images/cap15.png)

![État du CircuitBreaker](images/cap16.png)

### Architecture

- **MySQL** : Base de données partagée
- **pricing-service** (port 8082) : Service de calcul de prix
- **book-service-1** (port 8081) : Instance 1 du service de livres
- **book-service-2** (port 8083) : Instance 2 du service de livres
- **book-service-3** (port 8084) : Instance 3 du service de livres

### Technologies utilisées

- Spring Boot 3.2.0
- Resilience4j (Retry + CircuitBreaker)
- Spring Data JPA avec verrous pessimistes
- Spring Boot Actuator
- MySQL 8.0
- Docker & Docker Compose

