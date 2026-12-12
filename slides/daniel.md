# Slide di Daniel: correttezza ed efficienza (circa 6 minuti)

Sei slide: tre sulla correttezza (E1-E3 e mutation check, circa 3 minuti), tre sull'efficienza
(E4-E5, circa 3 minuti). Per ogni slide: titolo, una riga, figura o tabella, fonte dei numeri,
discorso. Tutti i numeri vengono dai report in `results/correctness/` e `results/efficiency/`
(run del 10 dicembre 2026). Macchina di tutte le misure: MacBook Air, 8 core, 8 GB di RAM,
heap JVM 3 GB, Java 21.

Formato per il deck (D7): **Titolo** = etichetta della slide; **Riga** = l'unica frase sotto il
titolo; **Figura** = cosa va al centro; **Nota a piè** = riga piccola in basso (macchina,
dataset); **Discorso** = cosa dico, non va sulla slide.

---

## Slide 1. Correttezza: come sappiamo che MergeList è giusto

**Riga:** confrontiamo MergeList con risposte che non usano il suo codice.

**Figura:** tabella a tre righe.

| | Contro che cosa | Dataset | Risultato |
|---|---|---|---|
| E1 | risposte calcolate a mano | 35 tabelle fatte a mano, 18 casi | 18 / 18 identici |
| E2 | due oracoli indipendenti | campione di 5.000 tabelle, 2.000 query, k = 1, 5, 10, 50 | 8.000 / 8.000 identici |
| E3 | i dati grezzi, senza indice | archivio intero, 500 query, k = 1, 10, 50 | 1.500 / 1.500 identici |

**Nota a piè:** oracolo 1 = forza bruta (ogni colonna in memoria, intersezione con HashSet);
oracolo 2 = BooleanQuery di Lucene (una clausola per valore, punteggio 1 ciascuna).
"Identico" = stessa lista, stesso ordine, stessi contatori.

**Fonte:** `results/correctness/e1.md`, `e2.md`, `e3.md`.

**Discorso (circa 50 s):**
Il professore ci ha chiesto di saper verificare il codice. La nostra regola: un numero di
MergeList vale solo se coincide con una risposta ottenuta in un altro modo. Le prove sono tre,
dalla più piccola alla più grande. E1: diciotto casi su tabelle scritte a mano, con la risposta
calcolata a mano prima di avere il codice: l'esempio delle slide, i due esercizi, i pareggi, i
valori assenti, la tabella della query da escludere. Diciotto su diciotto. E2: due oracoli che
non condividono codice con MergeList. La forza bruta confronta la query con ogni colonna, è
lenta ma ovviamente giusta. La BooleanQuery usa il motore di Lucene invece del nostro. Su
duemila query e quattro valori di k, ottomila liste identiche, ordine compreso. E3 lo
vediamo tra un momento.

---

## Slide 2. Il test vede gli errori? Mutation check

**Riga:** sei copie di MergeList con un errore ciascuna: il confronto di E2 le scopre tutte.

**Figura:** tabella.

| Copia di MergeList | Esito | Query che la scoprono (su 2.000) |
|---|---|---|
| copia fedele (controllo) | passa | 0 |
| si ferma un posting prima in ogni lista | scoperta | 1.570 |
| ignora lo spareggio per chiave | scoperta | 1.225 |
| non esclude la tabella della query | scoperta | 1.109 |
| conta due volte un valore | scoperta | 779 |
| non azzera set2count tra le query | scoperta | 2.000 |
| soglia del k-esimo sbagliata di uno | scoperta | 123 |

**Nota a piè:** stesse 2.000 query di E2 (1.000 colonne del campione con seed 42, 1.000
sintetiche); le copie stanno solo nel codice di test.

**Fonte:** `results/correctness/e2-mutation.md`.

**Discorso (circa 50 s):**
"Tutto identico" potrebbe voler dire che il test non guarda niente. Per escluderlo abbiamo
fatto copie di MergeList con un errore piccolo e voluto ciascuna, e le abbiamo date allo
stesso confronto. La copia fedele passa, tutte e sei le copie sbagliate vengono scoperte. Gli
errori grossi, come non azzerare i contatori tra una query e l'altra, li vedono quasi tutte le
query. Quelli sottili, come la soglia del k-esimo sbagliata di uno, solo 123 query su duemila:
quelle con un pareggio proprio al k-esimo posto. Per questo E2 usa quattro valori di k e query
sintetiche costruite apposta per creare pareggi: nel campione ci sono 3.701 pareggi a cavallo
del k-esimo posto.

---

## Slide 3. Correttezza sull'archivio intero (E3)

**Riga:** su 2,3 milioni di colonne, ogni risposta ricalcolata dai dati grezzi è identica.

**Figura:** due numeri grandi, "1.500 / 1.500 liste identiche" e "21.035 risultati
ricontrollati", e sotto uno schema a due frecce: archivio grezzo -> forza bruta in una passata
(49 s, nessun indice) -> confronto <- MergeList sull'indice (4,8 s per 1.500 ricerche).

**Nota a piè:** indice completo, 2.297.528 colonne; 500 colonne scelte a caso (seed 42), tabella
della query esclusa, k = 1, 10, 50; anche BooleanQuery 1.500 / 1.500 (53 s).

**Fonte:** `results/correctness/e3.md`.

**Discorso (circa 45 s):**
Il campione non basta: sull'archivio intero ci sono liste di centinaia di migliaia di colonne
che nel campione non compaiono. Allora abbiamo preso 500 colonne a caso dell'indice completo e
calcolato la risposta senza usare l'indice: una passata sull'archivio grezzo, che confronta
ogni colonna con tutte le 500 query insieme e tiene le prime 50. Così ogni overlap che MergeList
restituisce è ricalcolato dai dati originali, e se mancasse una colonna migliore la vedremmo.
Risultato: 1.500 liste identiche su 1.500. L'unica parte in comune tra le due strade è la
lettura e la normalizzazione delle tabelle, che abbiamo controllato a parte con una
ricostruzione indipendente in Python sul campione.

---

## Slide 4. Efficienza: quanto ci mette (E4)

**Riga:** mediana 0,29 ms per query, il 95% sotto 9,15 ms; il numero di valori della query non
conta.

**Figura:** `results/efficiency/fig-e4-latency-by-stratum.png` (box plot della latenza per
fascia di |Q|).

**Nota a piè:** indice completo; 800 colonne vere, 200 per fascia di |Q| (1-5, 6-20, 21-100,
oltre 100), seed 42, k = 10; un giro di riscaldamento, poi 5 ripetizioni in ordine casuale,
mediana per query; variazione tipica tra le ripetizioni 10-20%.

**Fonte:** `results/efficiency/e4.md`, `e4-strata.csv`.

**Discorso (circa 55 s):**
Per misurare il tempo abbiamo preso 800 colonne vere dell'indice completo, 200 per fascia di
grandezza della query. Prima un giro di riscaldamento, perché la prima esecuzione in Java è
sempre più lenta, poi cinque ripetizioni in ordine casuale, e per ogni query teniamo la
mediana. Su tutte le 800: mediana 0,29 millisecondi, novantacinquesimo percentile 9,15, massimo
16,5. La cosa interessante è il grafico: le mediane delle quattro fasce sono tutte tra 0,14 e
0,43 millisecondi, e la fascia con più valori non è la più lenta: il novantacinquesimo
percentile più alto, 14 millisecondi, è delle query con 1-5 valori. Quindi il tempo non
dipende da quanti valori ha la query. Da cosa
dipende lo mostra la slide successiva.

---

## Slide 5. Il tempo segue i posting letti (modello di costo)

**Riga:** tempo = 0,33 ms + 15 ns per posting letto, R² = 0,85 (contro |Q|: R² = 0,008).

**Figura:** `results/efficiency/fig-e4-time-vs-postings.png` (dispersione tempo / posting letti,
retta dei minimi quadrati).

**Nota a piè:** 920 valori su 9,16 milioni (lo 0,01%) compaiono in almeno 1.000 colonne:
sono il 21% dei posting dell'indice ma il 98% di quelli letti dalle 800 query.

**Fonte:** `results/efficiency/e4.md`, `e4-fit.csv`, `e4-queries.csv`.

**Discorso (circa 55 s):**
MergeList legge per intero la lista di ogni valore della query, quindi il suo costo dovrebbe
essere la somma delle lunghezze di quelle liste: i posting letti. È il modello di costo delle
slide. Il grafico lo conferma: tempo e posting letti stanno su una retta, 15 nanosecondi per
posting, e la retta spiega l'85% della variazione. Se invece usiamo il numero di valori della
query, la retta non spiega quasi niente: R² 0,008. Il motivo sono pochi valori frequentissimi:
920 valori, lo zero virgola zero uno per cento, sono quasi tutto quello che leggiamo. Le query
più lente sono le colonne dei partiti nelle tabelle elettorali: contengono "turnout", che sta
in 342.000 colonne. Basta quel solo valore per fare 15 millisecondi.

---

## Slide 6. Come cresce con i dati (E5)

**Riga:** 10 volte più tabelle: MergeList passa da 0,19 a 0,31 ms di mediana, e al p95 è da 8 a
12 volte più veloce di BooleanQuery.

**Figura:** `results/efficiency/fig-e5-latency.png` (mediana e p95 per 10, 25, 50, 100% delle
tabelle: MergeList, BooleanQuery, forza bruta sul 10%).

**Nota a piè:** stesse 200 query su tutti gli indici (50 per fascia di |Q|, prese dal 10%),
top-10 identica per tutti e tre i metodi (200 / 200); indice delle colonne da 37 a 295 MB,
costruzione da 6 a 55 s (più 48 s di lettura dell'archivio), una costruzione per frazione.

**Fonte:** `results/efficiency/e5.md`, `e5-summary.csv`, `e5-build.csv`.

**Discorso (circa 55 s):**
Ultima domanda: cosa succede quando i dati crescono. Abbiamo costruito l'indice sul 10, 25, 50 e
100% delle tabelle e fatto le stesse 200 query su tutti. La scala è logaritmica. MergeList, in
arancione, passa da 0,19 a 0,31 millisecondi di mediana e da 1,8 a 8,7 al novantacinquesimo
percentile: cresce, ma meno delle liste, che con dieci volte le tabelle diventano dieci volte
più lunghe. BooleanQuery legge gli stessi posting ma passa per il motore generale di Lucene:
sull'indice intero è circa due volte e mezzo più lenta in mediana e undici volte al
novantacinquesimo percentile, 98 millisecondi. La forza bruta,
provata solo sul 10%, è già a 49 millisecondi di mediana: senza indice si confronta la query
con ogni colonna. Le tre risposte sono identiche: cambia solo il tempo. L'indice cresce in modo
quasi lineare, da 37 a 295 megabyte.
