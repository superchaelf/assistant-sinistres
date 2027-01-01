![CElassaoui](frontend/public/logo.svg)

# Assistant Sinistres

Assistant qui répond aux questions d'un gestionnaire de sinistres à partir des contrats et procédures, **en citant ses sources**.

Projet personnel. L'assureur (CE Assurances) et tous les documents sont fictifs.

**Stack :** Java 17, Spring Boot 4.2, Spring AI 2.1, Python, LangChain, PostgreSQL + pgvector, Angular 21, Claude

## Aperçu de l’application développée

<p align="center">
  <img
    src="./screenshots/app1.png"
    alt="Aperçu de l'application"
    width="900"
  />
</p>

## Fonctionnement

```mermaid
flowchart LR
  A[Angular] -- question --> B[Spring Boot]
  B -- 1. vecteur de la question --> C[Modèle E5 local]
  B -- 2. passages proches --> D[(PostgreSQL + pgvector)]
  B -- 3. question + passages --> E[Claude]
  E -- 4. réponse avec citations, en continu --> A
```

Si aucun passage n'est assez proche de la question, l'assistant peut encore consulter un dossier avec ses outils. Sinon, il a pour consigne de dire qu'il n'a pas l'information.

## Outils MCP et validation humaine

`mcp-server` est une application séparée qui expose trois outils par le protocole MCP :

| Outil | Effet | Donné au modèle |
|---|---|---|
| `rechercherContrat` | Lecture | Oui |
| `consulterSinistre` | Lecture | Oui |
| `creerTache` | Modifie les données | **Non** |

```mermaid
sequenceDiagram
  actor G as Gestionnaire
  participant B as Backend
  participant C as Claude
  participant M as Serveur MCP
  G->>B: « Ajoute une relance pour SIN-2001 »
  B->>C: question + outils autorisés
  C->>B: proposerTache(...)
  B->>B: proposition enregistrée, EN_ATTENTE
  G->>B: clic sur « Créer la tâche »
  B->>M: creerTache(...)
```

- Le modèle ne reçoit jamais `creerTache`. La règle est dans le code (liste blanche), pas seulement dans le prompt.
- Une proposition ne peut être décidée qu'une fois, même si deux personnes cliquent en même temps.
- Si le serveur MCP tombe pendant une approbation, on peut réessayer sans créer de doublon (clé d'idempotence).

Limites : pas encore de connexion des utilisateurs, donc on ne sait pas *qui* a approuvé. Le serveur MCP n'a pas d'authentification et n'écoute que sur `127.0.0.1` : tout programme de la machine peut l'appeler directement.

## Agent d'analyse (Python, LangChain)

`agent-python` analyse un dossier complet. À partir d'un numéro de sinistre, le modèle choisit lui-même quels outils appeler, puis rédige une analyse et propose la suite.

```mermaid
flowchart LR
  A[Angular] -- SIN-2001 --> P[Agent LangChain]
  P <-- réflexion --> E[Claude]
  P -- lecture du dossier, MCP --> M[Serveur MCP Java]
  P -- recherche des règles --> B[Spring Boot]
  P -- proposition de tâche --> B
  B -- à valider --> A
```

- Le serveur MCP Java sert deux clients écrits dans deux langages, sans code spécifique.
- L'agent ne reçoit pas `creerTache` et ne peut proposer de tâche que sur le dossier analysé.
- Il est arrêté après 10 appels au modèle, pour ne pas tourner en rond.
- Sans clé API, un scénario fixe remplace le modèle. Les outils et les données restent réels.

Limite : la qualité des analyses rédigées par Claude n'est pas encore mesurée.

## Lancer le projet

Prérequis : Java 17+, Node 22.12+ et Python 3.11+. Le premier démarrage télécharge le modèle d'embedding (environ 135 Mo).

**1. Base de données**, au choix :

```bash
docker compose up -d
```

```bash
cd db-local && npm install && npm start
```

La seconde option fonctionne sans Docker, pour le développement uniquement.

**2. Serveur MCP** :

```bash
cd mcp-server && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

**3. Backend**, en mode démo (sans clé API) :

```bash
cd backend && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

Avec Docker, retirer `SPRING_PROFILES_ACTIVE=local` des deux commandes. Pour des réponses rédigées par Claude, définir `ANTHROPIC_API_KEY` puis utiliser le profil `claude` (ou `local,claude`). `CLAUDE_MODEL` permet de changer de modèle.

**4. Agent Python**, avec `ANTHROPIC_API_KEY` pour utiliser Claude :

```bash
cd agent-python && python3 -m venv .venv && .venv/bin/pip install -r requirements-dev.txt
```

```bash
cd agent-python && .venv/bin/python -m uvicorn agent.api:app --port 8000
```

**5. Frontend**, puis ouvrir http://localhost:4200 :

```bash
cd frontend && npx npm@11 install && npm start
```

## Choix techniques

| Choix | Raison |
|---|---|
| Un passage par section | Chaque règle reste entière et peut être citée précisément |
| Embeddings calculés localement | Gratuit, et les documents ne sont pas envoyés à un tiers pour l'indexation. Avec le profil `claude`, les passages utiles sont envoyés à l'API pour rédiger la réponse |
| Identifiant calculé depuis le contenu | Au redémarrage, seuls les passages modifiés sont réindexés |
| Score minimum de 0,83 | Réglé sur des questions de test, pour écarter le hors-sujet |
| Réponse en continu (SSE) | Le texte s'affiche dès les premiers mots |

## Qualité de la recherche

Sur 15 questions de test, la bonne section est en première position 13 fois, et parmi les passages retenus 15 fois.

Limites : l'échantillon est petit et a aussi servi à régler le seuil. Certaines questions voisines, comme le prix d'une assurance vie, passent le seuil. C'est alors au LLM de dire que les sources ne suffisent pas.

## Tests

```bash
cd backend && ./mvnw test
```

```bash
cd mcp-server && ./mvnw test
```

```bash
cd agent-python && .venv/bin/python -m pytest
```

```bash
cd backend && SPRING_PROFILES_ACTIVE=local SINISTRES_IT=true ./mvnw test -Dtest=RechercheIT
```

```bash
cd frontend && npx ng test --watch=false
```

