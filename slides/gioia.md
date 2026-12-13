# Slide di Gioia: sfide tecniche, demo e limiti (circa 7 minuti)

Sette slide: cinque sulle sfide tecniche (circa 3 minuti), una per la demo dal vivo (circa 3
minuti) e una sui limiti e sul riuso nel progetto finale (circa 1 minuto). Per ogni slide:
titolo, una riga, figura o tabella, fonte dei numeri, discorso. I numeri dell'indice sono
quelli dell'indice completo ricostruito l'11 dicembre 2026 dopo la modifica del normalizzatore
(#12); quelli della demo sono misurati lo stesso giorno sul portatile di Daniel (quello usato in
aula) e sul Mac di Gioia, a caldo.

Formato per il deck (D7): **Titolo** = etichetta della slide; **Riga** = l'unica frase sotto il
titolo; **Figura** = cosa va al centro; **Nota a piè** = riga piccola in basso (macchina,
dataset); **Discorso** = cosa dico, non va sulla slide.

---

## Slide 1. Lettura dell'archivio

**Riga:** l'archivio viene letto come un flusso, una tabella alla volta: 550.271 tabelle in una
passata di 42 s.

**Figura:** schema a quattro caselle in fila: `tables.tar.gz` (1 GB) -> gzip + tar letti in
streaming -> una tabella JSON alla volta (15,3 GB se estratto, mai su disco) -> indice delle
colonne (295 MB) + archivio delle tabelle (396 MB). Sotto, tabella:

| Particolarità del formato | Quante (archivio intero) | Scelta |
|---|---|---|
| tabella = lista di celle con coordinate, non una griglia | 43,5 milioni di celle | griglia ricostruita dalle coordinate |
| buchi nella griglia (celle mancanti sotto un rowspan) | 5,0% delle tabelle | il buco vale come cella vuota |
| nessuna riga di intestazione | 8,2% delle tabelle | intestazione = righe iniziali fatte solo di celle header |
| colonne copiate da un colspan sbagliato (fino a 130 volte) | 150.203 colonne (6,1%) | copia identica scartata |

**Nota a piè:** l'archivio contiene le 550.271 tabelle del dataset Mentor. Il JSON è letto con
un parser a flusso (Jackson), che non lo carica mai tutto in memoria. Tempi misurati su un Mac
con 8 core, con 3 GB di memoria assegnati a Java.

**Fonte:** `docs/dataset-format.md` sezioni 1 e 3 (conteggi di una passata completa,
`ReadStats`).

**Discorso (circa 40 s):**
Il dataset è un solo file JSON di 15 gigabyte, compresso in uno da un giga. I portatili hanno 8
giga di RAM e poco disco, quindi il file non viene mai estratto: viene decompresso al volo e
letto una tabella alla volta. Una passata intera richiede 42 secondi. Nel formato una tabella è
una lista di celle con le coordinate, quindi la griglia va ricostruita. Nell'archivio ci sono
buchi, tabelle senza intestazione e soprattutto colonne copiate decine di volte da un colspan
sbagliato. Le copie identiche vengono scartate, altrimenti riempirebbero la top-k con la stessa
colonna ripetuta. Per ogni scelta è stato contato quante tabelle o colonne riguarda
nell'archivio intero.

---

## Slide 2. Normalizzazione

**Riga:** "Spain", "SPAIN " e "23x15px Spain" devono diventare lo stesso valore, nelle celle e
nella query.

**Figura:** tabella prima / dopo, con la riga delle bandiere evidenziata.

| Cella | Valore nell'indice |
|---|---|
| `  SPAIN ` | `spain` |
| `23x15px Spain` (icona della bandiera) | `spain` |
| `—`, `-`, `n/a`, `?`, `unknown`, `tba` | nullo (non entra nell'insieme) |
| `vacant`, `x`, `0`, `no` | restano valori |

Sotto, due numeri: query "Country" (Martello tower): **14.415** posting letti prima della
correzione, **74.422** dopo; primo risultato: elenco dei paesi per debito estero, overlap 15 su 16.

**Nota a piè:** passi applicati a ogni cella e a ogni valore della query: forma Unicode NFKC,
minuscole, spazi ridotti a uno, dimensioni delle icone tolte (es. "23x15px"). I 10 segnaposto
diventano nulli: sono stati scelti sul campione perché significano "mancante" e compaiono in
almeno 5 tabelle. Verifica: un normalizzatore scritto a parte in Python dà lo stesso risultato
su tutti i 154.647 testi distinti del campione.

**Fonte:** `docs/dataset-format.md` sezione 4; `docs/demo.md` (numeri della query Country).

**Discorso (circa 35 s):**
La seconda difficoltà è decidere quando due celle sono lo stesso valore. Alle celle e ai valori
della query viene applicata la stessa funzione, che sistema maiuscole, spazi e Unicode. I
segnaposto come il trattino o "n/a" sono valori nulli e non devono far unire tabelle a caso. I
segnaposto sono stati scelti guardando il campione. Un caso è stato trovato provando il sistema:
le bandiere lasciano nel testo la dimensione dell'icona, come "23x15px Spain". Il 7,9% delle
celle non vuote del campione ne aveva una. Prima della correzione la colonna dei paesi si univa
solo ad altre colonne con bandiere, dopo si unisce a ogni elenco di paesi.

---

## Slide 3. Struttura dell'indice

**Riga:** ogni colonna è un documento, e l'indice salva solo quali colonne contengono un valore.

**Figura:** a sinistra lo schema di un documento Lucene (colonna `5a708eef...#0`: campo
`value` = un termine per valore distinto, più chiave, tabella, intestazione, pagina); a destra
la tabella dei numeri.

| Indice completo | |
|---|---|
| documenti (colonne con almeno un valore) | 2.297.528 |
| termini (valori distinti normalizzati) | 9.161.484 |
| posting | 24.892.563 |
| indice delle colonne / archivio delle tabelle | 295 MB / 396 MB |
| costruzione (una passata, un commit, un segmento) | 66,8 s |

**Nota a piè:** per ogni valore l'indice registra solo in quali colonne compare: niente
frequenze, posizioni, norme o copia del testo. Le tabelle complete, mostrate nella demo, stanno
in un secondo indice Lucene. Lucene rifiuta i valori oltre 32.766 byte: nell'archivio ce ne
sono 0.

**Fonte:** log G1 e G4 di `STATE.md`; `results/efficiency/e4.md` (termini e posting).

**Discorso (circa 40 s):**
Le slide del corso trattano ogni colonna come un insieme di valori. Quindi c'è un documento
Lucene per colonna e ogni valore distinto è un termine: la sua posting list è l'elenco delle
colonne che lo contengono. È stato tolto tutto quello che MergeList non usa: le frequenze,
perché un insieme non ha ripetizioni, le posizioni e i punteggi. L'indice ha 2,3 milioni di
colonne e 9,2 milioni di valori, occupa 295 megabyte e si costruisce in poco più di un minuto. È
unito in un solo segmento, così ogni valore della query si cerca in un solo dizionario. Le
tabelle intere servono solo per mostrarle nella demo, quindi stanno in un secondo indice
separato.

---

## Slide 4. Pareggi

**Riga:** a parità di overlap decide la chiave della colonna, così la lista è sempre la stessa.

**Figura:** l'esempio delle slide del corso (top-2 con due insiemi a 3 e due a 2): a sinistra
"la definizione accetta più risposte", a destra "la nostra: esattamente k risultati, overlap
decrescente, poi chiave crescente". Sotto: "nel test E2 il pareggio cade a cavallo del k-esimo
posto 3.701 volte".

**Nota a piè:** la chiave è "id tabella#numero colonna" ed è confrontata come testo, quindi
"t#10" viene prima di "t#2". Le colonne della tabella da cui viene la query non compaiono mai
nei risultati. La regola è stata fissata nel contratto prima di scrivere MergeList e gli
oracoli di verifica.

**Fonte:** `docs/contracts.md` sezione 3; `results/correctness/e2.md`, `e2-mutation.md`.

**Discorso (circa 35 s):**
La definizione di top-k del corso, quando c'è un pareggio al k-esimo posto, accetta più risposte
giuste. Per confrontare MergeList con altri metodi in modo esatto, lista contro lista, serviva
una regola fissa: overlap decrescente e, a parità, chiave della colonna crescente, sempre con
esattamente k risultati. La regola pesa molto: nel confronto di E2 il pareggio decide chi entra
nella top-k più di tremila volte, e la copia di MergeList che ignora lo spareggio viene scoperta
da 1.225 query su duemila.

---

## Slide 5. Uso della memoria

**Riga:** indicizzazione e ricerca girano su un portatile da 8 GB con heap di 3 GB.

**Figura:** tabella.

| Fase | Scelta | Memoria |
|---|---|---|
| lettura | un flusso, una tabella alla volta | una tabella |
| indicizzazione | buffer di 256 MB, un solo commit alla fine | picco circa 1,5 GB |
| ricerca | `set2count` = array di interi per documento, azzerato solo dove serve | 2,3 milioni di interi, circa 9 MB |
| top-k | solo i candidati con conteggio almeno pari al k-esimo ricevono la chiave e vengono ordinati | invece di tutti i candidati (359.277 nella query Party) |

**Nota a piè:** aprire l'indice completo richiede 5-8 s, perché per ogni colonna si caricano
in memoria l'id della tabella e il numero di colonna (circa 220 MB). Su disco: 1 GB di archivio
compresso e 0,7 GB di indice.

**Fonte:** log G1 e G2 di `STATE.md`; `docs/demo.md` (candidati della query Party).

**Discorso (circa 30 s):**
L'ultima difficoltà è la memoria. Durante l'indicizzazione Lucene accumula i documenti in un
buffer da 256 mega e scrive su disco una volta sola alla fine, con un picco intorno a un giga e
mezzo. Nella ricerca, il set2count delle slide è una mappa da colonna a contatore. Qui è un
array di interi indicizzato dal numero del documento: occupa nove mega, e dopo ogni query si
azzerano solo le caselle toccate. Per la top-k non vengono ordinati tutti i candidati, che
possono essere centinaia di migliaia. Prima si trova il conteggio del k-esimo, poi si ordinano
solo quelli che lo raggiungono. La risposta è la stessa, ed è stata verificata con gli oracoli
di E2.

---

## Slide 6. Demo dal vivo

**Riga:** si sceglie una colonna e si trovano le tabelle con cui fare il join.

**Figura:** lo screenshot della pagina della demo (query Country), il link della demo online
(https://joinable-table-search.denmarkeast.cloudapp.azure.com/) e i nomi delle quattro query.
La demo si mostra dal vivo, quindi i numeri non sono sulla slide: questa tabella va nelle note
del relatore, come riserva se lo schermo o la rete non funzionano:

| Query | Valori | Posting letti | Candidati | Tempo (ms) | Primo risultato |
|---|---|---|---|---|---|
| "Country", Martello tower | 16 | 74.422 | 39.682 | 2-3,3 | paesi per debito estero, overlap 15 |
| male \| female | 2 | 80 | 62 | 0,07-0,2 | valori di riferimento degli esami del sangue, overlap 2 |
| anni 2001-2010 | 10 | 106.843 | 25.993 | 2,3-3,1 | National League Championship Series, overlap 10 |
| "Party", Lewisham Deptford | 8 | 793.545 | 359.277 | 8,8-10 | elezione suppletiva di Leeds Central 1999, overlap 8 |

**Fonte:** `docs/demo.md` (copione, link di riserva, misure).

**Discorso (circa 3 minuti, segue il copione di `docs/demo.md`):**
La demo è online, all'indirizzo sulla slide: si può provare anche dopo. Cerco una tabella per
pagina Wikipedia: Martello tower. Sotto ogni tabella ci sono le sue
colonne; clicco "Country", e i suoi 16 valori distinti diventano la query. La tabella stessa è
esclusa, se no troverebbe se stessa. La riga scura dice cosa ha fatto MergeList: 16 posting
list, settantaquattromila posting, quasi quarantamila colonne candidate, e su 2,3 milioni ha tenuto le prime 10
in circa 2 millisecondi. Sono buoni join: paesi per debito estero, capitali, codici postali,
valute. La colonna arancione è quella del join, in grassetto i valori in comune. Ora "male" e
"female": due liste corte, meno di un decimo di millisecondo, ma il risultato è un join
accidentale, gli esami del sangue. Poi gli anni dal 2001 al 2010: overlap 10 su 10 con il
baseball, perfetto e senza senso. L'overlap misura i valori in comune, non il significato:
quanto spesso succede lo misura Fabio. Infine la query lenta: la colonna dei partiti di
un'elezione. Valori come Labour, Conservative, Turnout stanno in centinaia di migliaia di
tabelle elettorali: quasi ottocentomila posting, circa 9 millisecondi, quattro-cinque volte la query
dei paesi con metà dei valori. Il costo dipende da quanto sono lunghe le liste, non da quanti
valori ha la query: è il modello di costo che Daniel ha misurato.

---

## Slide 7. Limiti e riuso nel progetto finale

**Riga:** MergeList è esatto ma legge sempre tutte le liste, e l'overlap non tiene conto del
significato dei valori.

**Figura:** due colonne di punti.

| Limiti | Riuso |
|---|---|
| valori frequenti = liste lunghe: "turnout" sta in 341.967 colonne, la query Party legge 793.545 posting | un comando ricostruisce l'indice dall'archivio (66,8 s) |
| overlap alto senza significato: anni, sesso, partiti | `jts query` e la pagina della demo trovano le tabelle da integrare |
| join utili senza overlap: codici contro nomi, "00123" contro "123" | correttezza ricontrollabile con `jts verify` dopo ogni modifica |
| pareggi a overlap 1 (una query di un solo valore): si ordinano le chiavi di tutti i 341.967 candidati | |

**Nota a piè:** miglioramenti possibili: ProbeSet / JOSIE (leggere solo un prefisso delle
liste), selezione della top-k con un heap, verifica dei primi candidati con un LLM.

**Fonte:** `results/efficiency/e4.md` (query più lente, "turnout"); log D6 in `STATE.md`
(pareggi a overlap 1); `docs/demo.md`.

**Discorso (circa 50 s):**
I limiti sono due. Il primo è di efficienza: MergeList legge sempre ogni lista per intero, e i
valori come "turnout", che sta nel 15% di tutte le colonne, costano anche quando la query ha un
solo valore. ProbeSet e JOSIE, nelle slide del corso, leggono solo un prefisso delle liste. Sono
il passo successivo e non sono stati implementati. Il secondo limite è di efficacia, perché
l'overlap conta i valori in comune e non il significato. Gli anni e il sesso danno overlap alti
per caso, mentre codici e nomi della stessa cosa non si uniscono affatto. Per il progetto finale
il sistema si può già usare: un comando ricostruisce l'indice dall'archivio, una ricerca dà le
tabelle candidate, e i test di correttezza si rilanciano dopo ogni modifica. Un secondo stadio,
per esempio un LLM, potrebbe poi scartare i join accidentali.
