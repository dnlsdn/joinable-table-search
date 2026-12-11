# Slide di Fabio: dataset ed efficacia (circa 7 minuti)

Nove slide: cinque sul dataset (circa 4 minuti), quattro sull'efficacia (E6-E7, circa 3
minuti). Stesso formato di `slides/daniel.md`: **Titolo** = etichetta della slide; **Riga** =
l'unica frase sotto il titolo; **Figura** = cosa va al centro; **Nota a piè** = riga piccola in
basso; **Fonte** = file in `results/` o `evaluation/`; **Discorso** = cosa dico, non va sulla
slide.

Numeri del dataset: `jts stats` sull'archivio intero dopo la issue #12 (marcatori di dimensione
delle icone tolti), 11 dicembre 2026, letti da `results/dataset/summary.md` e controllati sul
campione con un conteggio indipendente (`analysis/verify_dataset_stats.py`, 0 differenze).

**Stato (11 dicembre, sera):** le slide del dataset (1-5) e le slide 6 e 9 sono complete. Le
slide 7 e 8 (risultati di E6 ed E7) aspettano i giudizi di Daniel e Gioia (issue #10) e
l'esperimento F5: sono marcate **DA COMPLETARE**, con la struttura già pronta; il deck lascia
un segnaposto.

---

## Slide 1. Il dataset: tabelle di Wikipedia

**Riga:** 550.271 tabelle da 267.495 pagine di Wikipedia, lette una alla volta da un archivio
di 15,3 GB.

**Figura:** tabella (le statistiche chieste dalla slide 4 dell'homework).

| | Archivio intero |
|---|---|
| tabelle | 550.271 |
| pagine di Wikipedia | 267.495 |
| colonne | 2.319.184 |
| celle di dati (senza le righe di intestazione) | 40.710.185 |
| righe di dati per tabella: media (mediana, max) | 17,16 (9, 6.101) |
| colonne per tabella: media (mediana, max) | 4,21 (4, 375) |
| celle nulle per tabella: media (mediana) | 9,62 (1) |
| valori distinti per colonna: media (mediana, max) | 10,73 (6, 5.989) |

**Nota a piè:** archivio Mentor `tables.tar.gz` (1 GB compresso, un file JSON di 15,3 GB, una
tabella per riga), mai estratto; cella nulla = vuota o segnaposto (`-`, `n/a`, ...), come la
definisce il Normalizer.

**Fonte:** `results/dataset/summary.md` (sezione "Slide 4 of the homework").

**Discorso (circa 50 s):**
Il dataset è l'archivio del progetto Mentor: tutte le tabelle di Wikipedia, mezzo milione,
da circa duecentosettantamila pagine. Non lo abbiamo mai decompresso: sono 15 GB di JSON, e lo
leggiamo come un flusso, una tabella alla volta. Una sola passata produce un file con una riga
per tabella e una riga per colonna, e da quei file vengono tutti i numeri che vedete. La
prima cosa da notare è la differenza tra media e mediana: in media una tabella ha 17 righe, ma
la metà ne ha al massimo 9; in media una colonna ha 11 valori distinti, ma la metà ne ha al
massimo 6. Le medie sono tirate su da poche tabelle enormi. Ogni numero di questa tabella è
stato ricontato sul campione di 5.000 tabelle con uno script Python scritto a parte: zero
differenze.

---

## Slide 2. Tabelle piccole e strette, con una coda lunga

**Riga:** metà delle tabelle ha al massimo 9 righe e 4 colonne, ma alcune arrivano a 6.101
righe e 375 colonne.

**Figura:** `results/dataset/fig-rows.png` (a sinistra) e `results/dataset/fig-columns.png` (a
destra), assi logaritmici.

**Nota a piè:** il punto isolato a 100 righe: 5.082 tabelle, 4.741 dalle pagine
`List_of_minor_planets` (asteroidi, 100 per tabella); 136 tabelle con più di 40 colonne non
sono disegnate.

**Fonte:** `results/dataset/fig-rows.png`, `fig-columns.png`, `dist-rows.csv`,
`dist-columns.csv`.

**Discorso (circa 45 s):**
A sinistra quante tabelle hanno una, due, tre righe e così via; a destra lo stesso per le
colonne. Gli assi sono logaritmici perché la distribuzione ha una coda lunga: su scala
normale vedreste solo una barra alta a sinistra. Il 60% delle tabelle ha al massimo dieci
righe; poi la curva scende quasi in linea retta fino a seimila righe. Il punto isolato a cento
righe non è un errore: sono le liste di asteroidi, che Wikipedia spezza in tabelle da cento.
Le colonne sono poche: mediana quattro. Per MergeList questo conta: una colonna corta è una
query con pochi valori, quindi poche posting list da leggere.

---

## Slide 3. Valori distinti: colonne chiave e colonne ripetitive

**Riga:** il 56,5% delle colonne ha tutti i valori diversi; il 17,5% ripete molto lo stesso
valore ("Italia, Italia, Italia").

**Figura:** `results/dataset/fig-distinct.png` (valori distinti per colonna, log) e
`results/dataset/fig-uniqueness.png` (distinti / celle non nulle).

**Nota a piè:** unicità calcolata sulle 2.234.862 colonne con almeno 2 celle non nulle;
ripetitiva = unicità al massimo 0,5. Intestazioni più comuni delle colonne ripetitive: party,
location, country, competition, club.

**Fonte:** `results/dataset/fig-distinct.png`, `fig-uniqueness.png`, `summary.md`.

**Discorso (circa 50 s):**
Per MergeList una colonna è un insieme di valori, quindi contano i valori distinti. La
mediana è sei: le query sono insiemi piccoli. A destra, per ogni colonna, il rapporto tra
valori distinti e celle piene. Più di metà delle colonne ha tutti i valori diversi: sono
colonne chiave, nomi di persone, squadre, titoli. Un sesto invece ripete molto, come
l'esempio "Italia, Italia, Italia" visto a lezione: partito, nazione, competizione. Queste
colonne sono categorie condivise da migliaia di tabelle, e sono la prima fonte di
sovrapposizioni casuali: due tabelle con "Labour" e "Conservative" si sovrappongono anche se
parlano di elezioni diverse. Lo ritroveremo nell'efficacia.

---

## Slide 4. Celle nulle e pagine con molte tabelle

**Riga:** il 13% delle celle è nullo; il 72,5% delle pagine ha una sola tabella, ma una ne ha
586.

**Figura:** `results/dataset/fig-nulls.png` (quota di celle nulle per tabella) e
`results/dataset/fig-tables-per-page.png` (tabelle per pagina, log).

**Nota a piè:** nulle = vuote (10,5% delle celle) o segnaposto (1.021.134 celle); 45,8% delle
tabelle senza celle nulle; pagina con 586 tabelle:
`Constituency_election_results_in_the_United_Kingdom_general_election,_1929`.

**Fonte:** `results/dataset/fig-nulls.png`, `fig-tables-per-page.png`, `summary.md`.

**Discorso (circa 45 s):**
Le celle nulle: quasi metà delle tabelle non ne ha nessuna, e il 92% ne ha al massimo il 30%.
Nel totale il 13% delle celle è nullo: vuoto, oppure un segnaposto come un trattino. Li
togliamo dagli insiemi, altrimenti il trattino unirebbe mezzo archivio. A destra, le tabelle
per pagina: di solito una, ma alcune pagine ne hanno centinaia, tutte con la stessa forma. Il
caso estremo sono i risultati elettorali inglesi: 586 tabelle in una pagina, una per collegio.
Infatti le intestazioni più comuni di tutto l'archivio sono party, candidate e votes. Questo
spiega molte cose che vedremo: le elezioni sono ovunque.

---

## Slide 5. Frequenza dei valori = lunghezza delle posting list

**Riga:** il 78,8% dei valori compare in una sola colonna, ma 920 valori compaiono in almeno
1.000 colonne e fanno da soli il 21,2% dei posting.

**Figura:** `results/dataset/fig-value-frequency.png` (per ogni valore, in quante colonne
compare; log-log) con accanto la tabellina dei valori più frequenti.

| Valore | Colonne |
|---|---|
| turnout | 341.967 |
| majority | 233.147 |
| swing | 111.256 |
| 1 | 78.669 |
| conservative | 74.307 |

**Nota a piè:** 9.161.484 valori distinti (i termini dell'indice), 24.892.563 posting (2,72
per valore in media); "turnout" è nel 14,7% delle colonne.

**Fonte:** `results/dataset/fig-value-frequency.png`, `top-values.csv`, `summary.md`.

**Discorso (circa 50 s):**
Questa è la statistica che lega il dataset all'algoritmo. Per ogni valore contiamo in quante
colonne compare: è esattamente la lunghezza della sua posting list nell'indice. Quasi l'80%
dei valori compare in una colonna sola: liste lunghe uno. Ma 920 valori compaiono in mille
colonne o più, e da soli fanno un quinto di tutti i posting. In cima ci sono "turnout",
"majority", "swing": non sono dati, sono le righe in fondo alle tabelle elettorali. Poi i
numeri piccoli, uno, due, zero. Una query che contiene "turnout" legge una lista di 340.000
colonne: è il costo che Daniel misura in E4. E sono anche le sovrapposizioni che non vogliono
dire niente, come vediamo adesso.

---

## Slide 6. Efficacia: come la misuriamo

**Riga:** 25 query estratte a caso per strato, i primi 10 risultati giudicati da noi: "posso
fare il join e ottenere attributi utili?"

**Figura:** tabella.

| | Entità | Categoriche | Numeriche | Totale |
|---|---|---|---|---|
| regola dello strato | colonna chiave, testo, quasi tutti valori diversi | non chiave, testo, valori ripetuti | almeno 80% numeri | |
| query | 10 | 8 | 7 | 25 |
| coppie (query, candidato) da giudicare | 148 | 128 | 137 | 413 |

Sotto la tabella, una riga: pool = unione dei top-10 di MergeList (250 coppie) e delle due
varianti di E7 (filtro 185, Jaccard 250); 83 coppie giudicate da due persone (kappa di Cohen).

**Nota a piè:** estrazione con seed 42 dentro ogni strato, almeno 5 valori distinti, almeno 10
risultati (8 colonne su 58 provate scartate per questo); una query per pagina. Giudizio
binario, alla cieca (non si vedono sistema, rango né overlap); Claude ha proposto un
suggerimento per ogni coppia, ogni giudizio è stato confermato o cambiato da una persona.

**Fonte:** `evaluation/queries.md`, `evaluation/guidelines.md`, `evaluation/pool.csv`.

**Discorso (circa 50 s):**
Correttezza ed efficienza dicono che MergeList trova le colonne con più valori in comune, e in
fretta. Ma quelle colonne servono? Abbiamo costruito un piccolo benchmark come a lezione:
collezione, query, giudizi. Venticinque colonne estratte a caso in tre strati: colonne di
entità, come nomi di squadre o persone; colonne categoriche, come una lega o un premio;
colonne numeriche, come anni e voti. Per ognuna abbiamo scritto il bisogno informativo, per
esempio "aggiungi attributi di questi club". Un risultato è utile se il join collega le
stesse entità reali e porta attributi nuovi; non è utile se i valori coincidono per caso. Non
si può giudicare tutto, quindi pooling: uniamo i primi dieci dei tre sistemi, 413 coppie,
divise in tre, e 83 giudicate due volte per misurare quanto siamo d'accordo.

---

## Slide 7. E6: quanti dei primi risultati sono join utili? (DA COMPLETARE)

**Riga:** DA COMPLETARE con il risultato principale (P@5 complessivo e lo strato migliore e
peggiore).

**Figura:** DA COMPLETARE: `results/effectiveness/fig-e6-precision.png` (barre P@1, P@5, P@10
per strato e complessivo, MergeList semplice), con la tabella dei numeri accanto.

| | Entità (10) | Categoriche (8) | Numeriche (7) | Tutte (25) |
|---|---|---|---|---|
| P@1 | ? | ? | ? | ? |
| P@5 | ? | ? | ? | ? |
| P@10 | ? | ? | ? | ? |
| kappa di Cohen (83 coppie doppie) | | | | ? |

**Nota a piè:** P@k = quota di risultati utili tra i primi k, media sulle query dello strato;
per strato 7-10 query: numeri indicativi.

**Fonte:** `results/effectiveness/` (F5, `evaluation/effectiveness.py`).

**Discorso (circa 45 s), traccia da completare con i numeri:**
P@5 è la quota di join utili tra i primi cinque risultati. [Risultato complessivo.] Ci
aspettiamo, e lo diremo con i numeri, che le colonne di entità vadano meglio: due liste degli
stessi club o delle stesse persone sono join veri; le numeriche peggio, perché anni e numeri
piccoli coincidono per caso. Il kappa dice se il giudizio è ripetibile: [valore e lettura].

---

## Slide 8. E7: filtri semplici aiutano? (DA COMPLETARE)

**Riga:** DA COMPLETARE (variante migliore e se la differenza su P@5 è significativa).

**Figura:** DA COMPLETARE: tabella P@5 (o figura `results/effectiveness/fig-e7-variants.png`).

| | Entità | Categoriche | Numeriche | Tutte | p (test di randomizzazione appaiato su P@5) |
|---|---|---|---|---|---|
| MergeList | ? | ? | ? | ? | - |
| filtro: via i candidati numerici o con meno di 3 valori | ? | ? | vuoto per 6 query su 7 | ? | ? |
| riordino per Jaccard dei primi 100 | ? | ? | ? | ? | ? |

**Nota a piè:** il filtro toglie le colonne in gran parte numeriche, quindi per le query
numeriche non lascia quasi nulla: 6 query numeriche su 7 hanno lista vuota, Q22 ne ha 5 (dal
pool). Come si conta una lista vuota in P@k va deciso in F5 e scritto qui.

**Fonte:** `results/effectiveness/` (F5), `evaluation/pool.csv`.

**Discorso (circa 40 s), traccia da completare con i numeri:**
Due varianti economiche. Il filtro scarta i candidati quasi tutti numerici o con meno di tre
valori; il riordino per Jaccard divide l'overlap per la dimensione dell'unione, così una
colonna enorme che contiene tutto non vince solo perché è grande. Il riordino cambia molto la
lista: dei suoi primi dieci, solo 92 coppie su 250 erano già nei primi dieci di MergeList.
[Risultato e significatività.] Il test di randomizzazione appaiato dice se la differenza
potrebbe venire dal caso con sole 25 query.

---

## Slide 9. Quando la sovrapposizione inganna

**Riga:** molto overlap non vuol dire un join utile: numeri piccoli, righe di riepilogo,
omonimi.

**Figura:** tabella di esempi veri dal pool.

| Query | Primo risultato o candidato | Perché non è un join |
|---|---|---|
| Q20 punti di speedway (0-12), Q24 coppe vinte (1-22) | tutti i primi 10: `ASCII`, `Hebrew_numerals`, `Chemical_element`, `Time_zone` | numeri piccoli: coincidono con tutto |
| Q23 voti di un'elezione comunale | `List_of_lakes_in_Minnesota`, sonate di Scarlatti, manoscritti | numeri uguali per caso |
| Q10 candidati di Birmingham Yardley | dal 3° posto altri collegi (North Norfolk, Warrington South) | in comune solo "majority", "turnout", "labour gain from conservative": righe di riepilogo |
| Q03 regine consorti di Castiglia | `List_of_mountains_of_Alberta` ("alberta"), `List_of_United_States_hurricanes` ("bertha", "isabel") | omonimi |
| Q06, Q14 | dieci candidati con un solo valore in comune: "abandoned", "upload photo" | segnaposto non riconosciuti |

**Nota a piè:** esempi dai risultati di `jts query` sull'indice intero (top-10, tabella della
query esclusa); stessi casi descritti nelle slide del corso (overlap senza join significativo).

**Fonte:** `evaluation/queries.md` ("What the draw already shows"), `evaluation/pool.csv`.

**Discorso (circa 45 s):**
Gli errori hanno sempre le stesse cause, e le avevamo già viste nelle statistiche. I numeri
piccoli: per una colonna di punti da zero a dodici i primi dieci risultati sono la tabella
ASCII, i numeri ebraici e i fusi orari. Le righe di riepilogo: "majority" e "turnout" stanno
in centinaia di migliaia di colonne e collegano elezioni che non c'entrano niente; invece i
primi tre risultati di Q04 hanno in comune i nomi dei candidati, in altre elezioni dello
stesso consiglio: quello è il caso buono. Gli omonimi: le regine Alberta, Bertha e Isabel portano alle montagne dell'Alberta e
agli uragani americani. MergeList fa
esattamente quello che deve, conta i valori in comune: il limite è la misura, non
l'algoritmo. Per questo a lezione si propone una seconda fase più costosa, per esempio un
LLM, che verifica i candidati trovati dall'indice.
