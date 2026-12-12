# Slide di Fabio: dataset ed efficacia (circa 7 minuti)

Nove slide: cinque sul dataset (circa 4 minuti), quattro sull'efficacia (E6-E7, circa 3
minuti). Stesso formato di `slides/daniel.md`: **Titolo** = etichetta della slide; **Riga** =
l'unica frase sotto il titolo; **Figura** = cosa va al centro; **Nota a piè** = riga piccola in
basso; **Fonte** = file in `results/` o `evaluation/`; **Discorso** = cosa dico, non va sulla
slide.

Numeri del dataset: `jts stats` sull'archivio intero dopo la issue #12 (marcatori di dimensione
delle icone tolti), 11 dicembre 2026, letti da `results/dataset/summary.md` e controllati sul
campione con un conteggio indipendente (`analysis/verify_dataset_stats.py`, 0 differenze).
Numeri dell'efficacia: `evaluation/effectiveness.py` sui giudizi completi (F5, 12 dicembre),
letti da `results/effectiveness/effectiveness.md`.

**Stato (12 dicembre):** tutte le nove slide sono complete. Titoli, righe e discorsi in forma
impersonale e con frasi semplici, come proposto da Daniel nella issue #16 (accettato da
Fabio); tabelle, figure e numeri invariati.

---

## Slide 1. Il dataset: tabelle di Wikipedia

**Riga:** L'archivio contiene 550.271 tabelle da 267.495 pagine di Wikipedia, 15,3 GB di JSON.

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
Il dataset è l'archivio del progetto Mentor, con tutte le tabelle di Wikipedia: mezzo milione,
da circa duecentosettantamila pagine. Non è mai stato decompresso, perché sono 15 GB di JSON:
viene letto come un flusso, una tabella alla volta. Una sola passata produce un file con una
riga per tabella e una riga per colonna, e da quei file vengono tutti i numeri di queste
slide. La differenza tra media e mediana è grande. In media una tabella ha 17 righe, ma la
metà ne ha al massimo 9. In media una colonna ha 11 valori distinti, ma la metà ne ha al
massimo 6. Le medie sono alte per colpa di poche tabelle enormi. Ogni numero di questa tabella
è stato ricontato sul campione di 5.000 tabelle con uno script Python scritto a parte, senza
differenze.

---

## Slide 2. Righe e colonne per tabella

**Riga:** Metà delle tabelle ha al massimo 9 righe e 4 colonne, ma alcune arrivano a 6.101
righe e 375 colonne.

**Figura:** `results/dataset/fig-rows.png` (a sinistra) e `results/dataset/fig-columns.png` (a
destra), assi logaritmici.

**Nota a piè:** il punto isolato a 100 righe: 5.082 tabelle, 4.741 dalle pagine
`List_of_minor_planets` (asteroidi, 100 per tabella); 136 tabelle con più di 40 colonne non
sono disegnate.

**Fonte:** `results/dataset/fig-rows.png`, `fig-columns.png`, `dist-rows.csv`,
`dist-columns.csv`.

**Discorso (circa 45 s):**
A sinistra si vede quante tabelle hanno una, due, tre righe e così via, a destra lo stesso per
le colonne. Gli assi sono logaritmici perché ci sono poche tabelle molto grandi, e su scala
normale si vedrebbe solo una barra alta a sinistra. Il 60% delle tabelle ha al massimo dieci
righe, poi la curva scende quasi in linea retta fino a seimila righe. Il punto isolato a cento
righe non è un errore: sono le liste di asteroidi, che Wikipedia divide in tabelle da cento.
Le colonne sono poche, con mediana quattro. Per MergeList questo conta, perché una colonna
corta è una query con pochi valori e quindi con poche posting list da leggere.

---

## Slide 3. Valori distinti per colonna

**Riga:** Il 56,5% delle colonne ha tutti i valori diversi, mentre il 17,5% ripete molto lo
stesso valore.

**Figura:** `results/dataset/fig-distinct.png` (valori distinti per colonna, log) e
`results/dataset/fig-uniqueness.png` (distinti / celle non nulle).

**Nota a piè:** unicità calcolata sulle 2.234.862 colonne con almeno 2 celle non nulle;
ripetitiva = unicità al massimo 0,5. Intestazioni più comuni delle colonne ripetitive: party,
location, country, competition, club.

**Fonte:** `results/dataset/fig-distinct.png`, `fig-uniqueness.png`, `summary.md`.

**Discorso (circa 50 s):**
Per MergeList una colonna è un insieme di valori, quindi contano i valori distinti. La mediana
è sei, quindi le query sono insiemi piccoli. A destra c'è, per ogni colonna, il rapporto tra
valori distinti e celle piene. Più di metà delle colonne ha tutti i valori diversi: sono
colonne chiave, con nomi di persone, squadre, titoli. Un sesto invece ripete molto, come
l'esempio "Italia, Italia, Italia" visto a lezione: partito, nazione, competizione. Queste
colonne sono categorie presenti in migliaia di tabelle, e sono la prima causa di
sovrapposizioni casuali. Due tabelle con "Labour" e "Conservative" si sovrappongono anche se
parlano di elezioni diverse. Lo stesso problema torna nella parte sull'efficacia.

---

## Slide 4. Celle nulle e tabelle per pagina

**Riga:** Il 13% delle celle è nullo. Il 72,5% delle pagine ha una sola tabella, ma una ne ha
586.

**Figura:** `results/dataset/fig-nulls.png` (quota di celle nulle per tabella) e
`results/dataset/fig-tables-per-page.png` (tabelle per pagina, log).

**Nota a piè:** nulle = vuote (10,5% delle celle) o segnaposto (1.021.134 celle); 45,8% delle
tabelle senza celle nulle; pagina con 586 tabelle:
`Constituency_election_results_in_the_United_Kingdom_general_election,_1929`.

**Fonte:** `results/dataset/fig-nulls.png`, `fig-tables-per-page.png`, `summary.md`.

**Discorso (circa 45 s):**
Quasi metà delle tabelle non ha celle nulle, e il 92% ne ha al massimo il 30%. Nel totale il
13% delle celle è nullo, cioè vuoto oppure con un segnaposto come un trattino. Queste celle
vengono tolte dagli insiemi, altrimenti il trattino unirebbe mezzo archivio. A destra ci sono
le tabelle per pagina. Di solito è una, ma alcune pagine ne hanno centinaia, tutte con la
stessa forma. Il caso estremo sono i risultati elettorali inglesi, con 586 tabelle in una
pagina, una per collegio. Infatti le intestazioni più comuni di tutto l'archivio sono party,
candidate e votes. Per questo le elezioni tornano spesso anche nelle prossime slide.

---

## Slide 5. Frequenza dei valori

**Riga:** Il 78,8% dei valori compare in una sola colonna, ma 920 valori compaiono in almeno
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
Questa statistica collega il dataset all'algoritmo. Per ogni valore si conta in quante colonne
compare, che è la lunghezza della sua posting list nell'indice. Quasi l'80% dei valori compare
in una colonna sola. Però 920 valori compaiono in mille colonne o più, e da soli fanno un
quinto di tutti i posting. In cima ci sono "turnout", "majority" e "swing", che vengono dalle
righe in fondo alle tabelle elettorali. Poi ci sono i numeri piccoli: uno, due, zero. Una
query che contiene "turnout" legge una lista di 340.000 colonne, ed è il costo misurato in E4.
Questi valori danno anche le sovrapposizioni senza significato, che si vedono nella parte
sull'efficacia.

---

## Slide 6. Come è stata misurata l'efficacia

**Riga:** Per 25 query estratte a caso per strato sono stati giudicati i primi 10 risultati:
il join è possibile e porta attributi utili?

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
Le prove di correttezza e di efficienza dicono che MergeList trova le colonne con più valori
in comune, e in poco tempo. Resta da capire se quelle colonne servono. Per questo è stato
costruito un piccolo benchmark come a lezione, con una collezione, delle query e dei giudizi.
Sono state estratte a caso venticinque colonne in tre strati: colonne di entità, come nomi di
squadre o persone, colonne categoriche, come una lega o un premio, e colonne numeriche, come
anni e voti. Per ognuna è stato scritto il bisogno informativo, per esempio "aggiungi
attributi di questi club". Un risultato è utile se il join collega le stesse entità reali e
porta attributi nuovi, non è utile se i valori coincidono per caso. Non si può giudicare
tutto, quindi si usa il pooling: si uniscono i primi dieci risultati dei tre sistemi. Sono 413
coppie, divise tra tre persone, e 83 sono state giudicate due volte per misurare l'accordo.

---

## Slide 7. Precisione dei risultati (E6)

**Riga:** Tra i primi cinque risultati il 30% è un join utile, il 46% per le colonne di entità
e nessuno per le colonne numeriche.

**Figura:** grafico a barre P@1, P@5, P@10 per strato e complessivo (MergeList semplice),
disegnato dal deck da questa tabella, con la tabella sotto. Lo stesso grafico fatto da F5 è
`results/effectiveness/fig-e6-precision.png`.

| | Entità (10) | Categoriche (8) | Numeriche (7) | Tutte (25) |
|---|---|---|---|---|
| P@1 | 0,500 | 0,375 | 0,000 | 0,320 |
| P@5 | 0,460 | 0,375 | 0,000 | 0,304 |
| P@10 | 0,440 | 0,362 | 0,000 | 0,292 |
| kappa di Cohen (83 coppie doppie) | | | | 0,965 |

**Nota a piè:** P@k = utili tra i primi k diviso k, media sulle query; intervallo bootstrap al
95% di P@5 su tutte: 0,14-0,47 (7-10 query per strato, numeri indicativi); kappa sovrastimato,
i giudici hanno confermato i suggerimenti di Claude.

**Fonte:** `results/effectiveness/effectiveness.md`, `summary.csv`, `agreement.csv`,
`per-query.csv` (`evaluation/effectiveness.py`).

**Discorso (circa 50 s):**
P@5 è la quota di join utili tra i primi cinque risultati, in media sulle query. Su tutte le
venticinque query vale 0,30, cioè circa un risultato e mezzo su cinque serve davvero. Il valore
cambia molto da uno strato all'altro. Per le colonne di entità P@5 è 0,46, e il primo
risultato è utile in metà dei casi, perché due liste degli stessi club o degli stessi politici
sono join veri. Per le colonne categoriche è 0,375. Per le colonne numeriche è zero, perché
anni, voti e numeri piccoli coincidono per caso con qualsiasi tabella. Le query sono quasi
sempre tutto o niente: quindici su venticinque non hanno nessun risultato utile tra i primi
cinque, sei li hanno tutti utili. Con così poche query l'intervallo di confidenza è largo, da
0,14 a 0,47. L'accordo tra i giudici è alto, con kappa 0,965 e una sola coppia in disaccordo
su 83. Però è sovrastimato, perché ogni giudice ha confermato i suggerimenti di Claude.

---

## Slide 8. Confronto con due varianti (E7)

**Riga:** Nessuna delle due varianti migliora MergeList. Il filtro dà gli stessi valori, il
riordino per Jaccard perde 0,016 su P@5, con p = 0,50.

**Figura:** grafico a barre di P@5 per strato e complessivo, una barra per sistema, disegnato
dal deck da questa tabella, con la tabella sotto. Lo stesso grafico fatto da F5 è
`results/effectiveness/fig-e7-variants.png`.

| P@5 | Entità | Categoriche | Numeriche | Tutte | p (test di randomizzazione appaiato su P@5) |
|---|---|---|---|---|---|
| MergeList | 0,460 | 0,375 | 0,000 | 0,304 | - |
| filtro: via i candidati numerici o con meno di 3 valori | 0,460 | 0,375 | 0,000 (vuoto per 6 query su 7) | 0,304 | 1,00 |
| riordino per Jaccard dei primi 100 | 0,420 | 0,375 | 0,000 | 0,288 | 0,50 |

**Nota a piè:** sulle query Q01-Q18 il filtro restituisce gli stessi primi 10 di MergeList;
sulle numeriche lascia 0 risultati (Q22: 5), e i posti mancanti contano come non utili.
Jaccard differisce da MergeList solo su Q01 e Q04 (test esatto).

**Fonte:** `results/effectiveness/effectiveness.md`, `tests.csv`, `per-query.csv`,
`evaluation/pool.csv`.

**Discorso (circa 45 s):**
Sono state provate due varianti semplici. Il filtro scarta i candidati quasi tutti numerici o
con meno di tre valori. Il riordino per Jaccard divide l'overlap per la dimensione
dell'unione, così una colonna enorme non vince solo perché è grande. Il riordino cambia molto
la lista: dei suoi primi dieci, solo 92 coppie su 250 erano già nei primi dieci di MergeList.
Nessuna delle due varianti migliora la precisione. Sulle query di testo il filtro non cambia
niente, perché i primi dieci di MergeList erano già colonne di testo con almeno tre valori.
Sulle query numeriche toglie tutto, quindi la precisione resta zero. Jaccard cambia molti
risultati ma quasi mai il giudizio: P@5 scende da 0,304 a 0,288, perché in due query di
entità perde un risultato utile tra i primi cinque. Il test di randomizzazione appaiato dice
se la differenza può venire dal caso, visto che le query sono solo 25. Il valore p è 0,5,
quindi nessuna differenza è dimostrata.

---

## Slide 9. Esempi di join non utili

**Riga:** Un overlap alto può venire da numeri piccoli, righe di riepilogo e omonimi.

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
Gli errori hanno quasi sempre le stesse cause, già viste nelle statistiche. La prima sono i
numeri piccoli: per una colonna di punti da zero a dodici i primi dieci risultati sono la
tabella ASCII, i numeri ebraici e i fusi orari. La seconda sono le righe di riepilogo:
"majority" e "turnout" stanno in centinaia di migliaia di colonne e collegano elezioni che non
c'entrano niente. C'è anche il caso buono: i primi tre risultati di Q04 hanno in comune i nomi
dei candidati, in altre elezioni dello stesso consiglio. La terza sono gli omonimi: le regine
Alberta, Bertha e Isabel portano alle montagne dell'Alberta e agli uragani americani.
MergeList conta i valori in comune, e lo fa giusto. Il limite sta nella misura. Per questo a
lezione si propone una seconda fase più costosa, per esempio un LLM, che verifica i candidati
trovati dall'indice.
