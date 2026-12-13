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

## Slide 1. Correttezza: tre esperimenti

**Riga:** MergeList è stato confrontato con risposte ottenute senza usare il suo codice.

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
Un risultato di MergeList vale solo se coincide con una risposta ottenuta in un altro modo. Le
prove sono tre, dalla più piccola alla più grande. La prima, E1, usa diciotto casi su tabelle
scritte a mano, con la risposta calcolata a mano prima di avere il codice. Ci sono l'esempio
delle slide, i due esercizi, i pareggi, i valori assenti e la tabella della query da escludere.
Sono giusti tutti e diciotto. La seconda, E2, confronta MergeList con due metodi che non usano
il suo codice. Uno è la forza bruta, che confronta la query con ogni colonna: è lenta, ma è
facile vedere che è giusta. L'altro è la BooleanQuery, che usa il motore di Lucene. Con duemila
query e quattro valori di k le ottomila liste sono identiche, anche nell'ordine. La terza, E3,
è sull'archivio intero e arriva tra due slide.

---

## Slide 2. Mutation check

**Riga:** Sono state fatte sei copie di MergeList con un errore ciascuna, e il test E2 le trova
tutte.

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
Se il test dice sempre che è tutto uguale, può anche darsi che sia il test a non accorgersi
degli errori. Per controllarlo sono state fatte sei copie di MergeList, ognuna con un errore
messo apposta, e sono state passate allo stesso test. La copia senza errori passa, le sei
sbagliate vengono scoperte tutte. Un errore grosso, come non azzerare i contatori tra una query
e l'altra, lo vedono tutte le query. Un errore più sottile, come la soglia del k-esimo
sbagliata di uno, lo vedono solo 123 query su duemila, quelle in cui il k-esimo ha un overlap
più basso di tutti quelli prima. Lo spareggio sbagliato invece si vede solo con i pareggi. Per
questo E2 usa quattro valori di k e anche query sintetiche fatte apposta per avere pareggi. Nel
campione i pareggi a cavallo del k-esimo posto sono 3.701.

---

## Slide 3. Correttezza sull'archivio intero (E3)

**Riga:** Le risposte sono state ricalcolate dai dati grezzi, su 2,3 milioni di colonne, e sono
tutte identiche.

**Figura:** due numeri grandi, "1.500 / 1.500 liste identiche" e "21.035 risultati
ricontrollati", e sotto uno schema a due frecce: archivio grezzo -> forza bruta in una passata
(49 s, nessun indice) -> confronto <- MergeList sull'indice (4,8 s per 1.500 ricerche).

**Nota a piè:** indice completo, 2.297.528 colonne; 500 colonne scelte a caso (seed 42), tabella
della query esclusa, k = 1, 10, 50; anche BooleanQuery 1.500 / 1.500 (53 s).

**Fonte:** `results/correctness/e3.md`.

**Discorso (circa 45 s):**
Il campione non basta, perché sull'archivio intero ci sono liste di centinaia di migliaia di
colonne che nel campione non compaiono. Sono state prese 500 colonne a caso dell'indice
completo e la risposta è stata calcolata senza usare l'indice, con una passata sull'archivio
grezzo che confronta ogni colonna con tutte le 500 query e tiene le prime 50. In questo modo
ogni overlap di MergeList è ricalcolato dai dati originali, e se mancasse una colonna migliore
si vedrebbe. Le 1.500 liste sono tutte identiche. L'unica parte in comune tra i due metodi è la
lettura e la normalizzazione delle tabelle, che è stata controllata a parte, sul campione, con
una versione indipendente scritta in Python.

---

## Slide 4. Tempi di ricerca (E4)

**Riga:** La mediana è 0,29 ms per query e il 95% delle query sta sotto i 9,15 ms.

**Figura:** `results/efficiency/fig-e4-latency-by-stratum.png` (box plot della latenza per
fascia di |Q|).

**Nota a piè:** indice completo; 800 colonne vere, 200 per fascia di |Q| (1-5, 6-20, 21-100,
oltre 100), seed 42, k = 10; un giro di riscaldamento, poi 5 ripetizioni in ordine casuale,
mediana per query; variazione tipica tra le ripetizioni 10-20%.

**Fonte:** `results/efficiency/e4.md`, `e4-strata.csv`.

**Discorso (circa 55 s):**
Per misurare il tempo sono state usate 800 colonne vere dell'indice completo, 200 per ogni
fascia di grandezza della query. Prima c'è un giro di riscaldamento, perché in Java la prima
esecuzione è sempre più lenta. Poi ogni query viene ripetuta cinque volte in ordine casuale e
si tiene la mediana. Su tutte le 800 la mediana è 0,29 millisecondi, il novantacinquesimo
percentile è 9,15 e il massimo è 16,5. Nel grafico le mediane delle quattro fasce stanno tutte
tra 0,14 e 0,43 millisecondi, quindi sono vicine tra loro. Il novantacinquesimo percentile più
alto, 14 millisecondi, è quello delle query più piccole, con 1-5 valori.
Quindi il tempo non dipende da quanti valori ha la query. Da cosa dipende si vede nella
prossima slide.

---

## Slide 5. Tempo e posting letti (E4)

**Riga:** Il tempo dipende da quanti posting si leggono, non da quanti valori ha la query.

**Figura:** `results/efficiency/fig-e4-time-vs-postings.png` (dispersione tempo / posting letti,
retta dei minimi quadrati).

**Nota a piè:** i 920 valori presenti in almeno 1.000 colonne (lo 0,01% di 9,16 milioni) fanno
il 21% dei posting dell'indice e il 98% di quelli letti dalle 800 query.

**Fonte:** `results/efficiency/e4.md`, `e4-fit.csv`, `e4-queries.csv`.

**Discorso (circa 55 s):**
MergeList legge per intero la lista di ogni valore della query, quindi il costo dovrebbe essere
la somma delle lunghezze di quelle liste, cioè i posting letti. È il modello di costo delle
slide del corso. Nel grafico tempo e posting letti stanno più o meno su una retta: ogni posting
costa 15 nanosecondi, e la retta spiega l'85% della variazione. Se al posto dei posting si usa
il numero di valori della query, la retta non spiega quasi niente, con un R² di 0,008. Il
motivo sono pochi valori molto frequenti: 920 valori, lo 0,01% del totale, fanno quasi tutti i
posting letti. Quasi tutte le query più lente vengono dalle tabelle elettorali, perché
contengono "turnout", che sta in 342.000 colonne. Basta quel valore per arrivare a 15
millisecondi.

---

## Slide 6. Scalabilità (E5)

**Riga:** Con dieci volte più tabelle la mediana di MergeList passa da 0,19 a 0,31 ms.

**Figura:** `results/efficiency/fig-e5-latency.png` (mediana e p95 per 10, 25, 50, 100% delle
tabelle: MergeList, BooleanQuery, forza bruta sul 10%).

**Nota a piè:** stesse 200 query su tutti gli indici (50 per fascia di |Q|, prese dal 10%),
top-10 identica per tutti e tre i metodi (200 / 200); indice delle colonne da 37 a 295 MB,
costruzione da 6 a 55 s (più 48 s di lettura dell'archivio), una costruzione per frazione.

**Fonte:** `results/efficiency/e5.md`, `e5-summary.csv`, `e5-build.csv`.

**Discorso (circa 55 s):**
Qui si vede cosa succede quando i dati crescono. L'indice è stato costruito sul 10, 25, 50 e
100% delle tabelle, e su tutti sono state fatte le stesse 200 query. La scala è logaritmica.
MergeList, in arancione, passa da 0,19 a 0,31 millisecondi di mediana e da 1,8 a 8,7 al
novantacinquesimo percentile. Cresce, ma meno delle liste, che con dieci volte le tabelle
diventano dieci volte più lunghe. BooleanQuery legge gli stessi posting ma passa per il motore
generale di Lucene. Sull'indice intero è circa due volte e mezzo più lenta in mediana e undici
volte al novantacinquesimo percentile, con 98 millisecondi. La forza bruta è stata provata solo
sul 10% ed è già a 49 millisecondi di mediana, perché senza indice la query va confrontata con
ogni colonna. Le risposte dei tre metodi sono identiche, cambia solo il tempo. L'indice cresce
in modo quasi lineare, da 37 a 295 megabyte.
