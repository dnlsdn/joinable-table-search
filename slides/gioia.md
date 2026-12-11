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

## Slide 1. Da 15 GB di JSON a un indice, senza estrarre nulla

**Riga:** l'archivio si legge come un flusso, una tabella alla volta: 550.271 tabelle in una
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

**Nota a piè:** archivio Mentor `tables`, 550.271 tabelle; lettura con il parser streaming di
Jackson; misure sul Mac (8 core), heap JVM 3 GB.

**Fonte:** `docs/dataset-format.md` sezioni 1 e 3 (conteggi di una passata completa,
`ReadStats`).

**Discorso (circa 40 s):**
Il dataset è un solo file JSON di 15 gigabyte, compresso in uno da un giga. I nostri portatili
hanno 8 giga di RAM e poco disco, quindi non lo estraiamo mai: lo decomprimiamo al volo e
leggiamo una tabella alla volta. Una passata intera richiede 42 secondi. Il formato è
particolare: una tabella non è una griglia ma una lista di celle con le coordinate, quindi la
griglia la ricostruiamo noi. Lungo la strada abbiamo trovato buchi, tabelle senza intestazione
e soprattutto colonne copiate decine di volte da un colspan sbagliato: le copie identiche le
scartiamo, altrimenti riempirebbero la top-k con la stessa colonna ripetuta. Ogni scelta ha il
suo conteggio sull'archivio intero.

---

## Slide 2. Normalizzare: la stessa funzione per le celle e per la query

**Riga:** l'overlap ha senso solo se "Spain", "SPAIN " e "23x15px Spain" diventano lo stesso
valore.

**Figura:** tabella prima / dopo, con la riga delle bandiere evidenziata.

| Cella | Valore nell'indice |
|---|---|
| `  SPAIN ` | `spain` |
| `23x15px Spain` (icona della bandiera) | `spain` |
| `—`, `-`, `n/a`, `?`, `unknown`, `tba` | nullo (non entra nell'insieme) |
| `vacant`, `x`, `0`, `no` | restano valori |

Sotto, due numeri: query "Country" (Martello tower): **14.415** posting letti prima della
correzione, **74.422** dopo; primo risultato: elenco dei paesi per debito estero, overlap 15 su 16.

**Nota a piè:** NFKC, minuscole, spazi compattati, marcatori `NxNpx` delle icone tolti, 10
segnaposto scelti sul campione (significano "mancante" e compaiono in almeno 5 tabelle);
controllo: un normalizzatore Python scritto indipendentemente dà lo stesso risultato su tutti
i 154.647 testi distinti del campione.

**Fonte:** `docs/dataset-format.md` sezione 4; `docs/demo.md` (numeri della query Country).

**Discorso (circa 35 s):**
La seconda sfida è decidere quando due celle sono lo stesso valore. Applichiamo la stessa
funzione alle celle quando indicizziamo e ai valori della query: maiuscole, spazi, Unicode, e i
segnaposto come trattino o "n/a", che sono valori nulli e non devono far unire tabelle a caso.
I segnaposto li abbiamo scelti guardando il campione, non a intuito. Un caso trovato provando
il sistema: le bandiere lasciano nel testo la dimensione dell'icona, "23x15px Spain". Il 7,9%
delle celle non vuote del campione ne aveva una. Prima della correzione la colonna dei paesi si univa
solo ad altre colonne con bandiere; dopo, si unisce a ogni elenco di paesi.

---

## Slide 3. Progettare l'indice: un documento per colonna

**Riga:** MergeList deve sapere solo quali colonne contengono un valore: l'indice salva solo
quello.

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

**Nota a piè:** `value` indicizzato con le sole occorrenze (DOCS), senza frequenze, posizioni,
norme né valore salvato; tabelle per la visualizzazione in un secondo indice Lucene; valori
oltre il limite di 32.766 byte di Lucene: 0 nell'archivio.

**Fonte:** log G1 e G4 di `STATE.md`; `results/efficiency/e4.md` (termini e posting).

**Discorso (circa 40 s):**
Le slide del corso trattano ogni colonna come un insieme di valori. Quindi un documento Lucene
per colonna, e ogni valore distinto è un termine: la sua posting list è proprio l'elenco delle
colonne che lo contengono. Abbiamo tolto tutto quello che MergeList non usa: niente frequenze,
perché un insieme non ha ripetizioni, niente posizioni, niente punteggi. Il risultato sono 2,3
milioni di colonne e 9,2 milioni di valori in 295 megabyte, costruiti in poco più di un
minuto. L'indice è unito in un solo segmento, così ogni valore della query si cerca in un solo
dizionario. Le tabelle intere, che servono solo per mostrarle nella demo, stanno in un secondo
indice separato.

---

## Slide 4. Pareggi e determinismo

**Riga:** a parità di overlap decide la chiave della colonna: due implementazioni corrette
danno la stessa lista, ordine compreso.

**Figura:** l'esempio delle slide del corso (top-2 con due insiemi a 3 e due a 2): a sinistra
"la definizione accetta più risposte", a destra "la nostra: esattamente k risultati, overlap
decrescente, poi chiave crescente". Sotto: "nel test E2 il pareggio cade a cavallo del k-esimo
posto 3.701 volte".

**Nota a piè:** chiave = `<id tabella>#<indice colonna>`, confronto tra stringhe (`t#10` viene
prima di `t#2`); le colonne della tabella da cui viene la query sono escluse; regola fissata nel
contratto prima di scrivere MergeList e gli oracoli.

**Fonte:** `docs/contracts.md` sezione 3; `results/correctness/e2.md`, `e2-mutation.md`.

**Discorso (circa 35 s):**
La definizione di top-k del corso, quando c'è un pareggio al k-esimo posto, accetta più
risposte giuste. Ma noi volevamo confrontare MergeList con altri metodi in modo esatto, lista
contro lista. Così abbiamo fissato una regola: overlap decrescente e, a parità, chiave della
colonna crescente, e sempre esattamente k risultati. Non è un dettaglio: nel confronto di
Daniel il pareggio decide chi entra nella top-k più di tremila volte, e la copia di MergeList
che ignora lo spareggio viene scoperta da 1.225 query su duemila.

---

## Slide 5. Restare in 8 GB di RAM

**Riga:** indicizzazione e ricerca girano su un portatile da 8 GB con heap di 3 GB.

**Figura:** tabella.

| Fase | Scelta | Memoria |
|---|---|---|
| lettura | un flusso, una tabella alla volta | una tabella |
| indicizzazione | buffer di 256 MB, un solo commit alla fine | picco circa 1,5 GB |
| ricerca | `set2count` = array di interi per documento, azzerato solo dove serve | 2,3 milioni di interi, circa 9 MB |
| top-k | solo i candidati con conteggio almeno pari al k-esimo ricevono la chiave e vengono ordinati | invece di tutti i candidati (359.277 nella query Party) |

**Nota a piè:** apertura dell'indice completo 5-8 s (tabella e colonna di ogni documento
caricate in memoria, circa 220 MB di heap); disco: 1 GB di archivio + 0,7 GB di indice.

**Fonte:** log G1 e G2 di `STATE.md`; `docs/demo.md` (candidati della query Party).

**Discorso (circa 30 s):**
L'ultima sfida è la memoria. Indicizzando, Lucene accumula i documenti in un buffer da 256
mega e scrive su disco una volta sola alla fine: il picco resta intorno a un giga e mezzo. In
ricerca, il set2count delle slide è una mappa da colonna a contatore: noi la teniamo come un
array di interi indicizzato dal numero del documento, nove mega, e dopo ogni query azzeriamo
solo le caselle toccate. E per la top-k non ordiniamo tutti i candidati, che possono essere
centinaia di migliaia: prima troviamo il conteggio del k-esimo, poi ordiniamo solo quelli che lo
raggiungono. La risposta è la stessa, lo verificano gli oracoli di Daniel.

---

## Slide 6. Demo dal vivo

**Riga:** dalla pagina Wikipedia alla colonna, dalla colonna alle tabelle con cui si può fare
il join.

**Figura:** la pagina della demo dal vivo (`jts serve index/full`, http://localhost:8080/).
Se lo schermo non funziona, questa tabella:

| Query | Valori | Posting letti | Candidati | Tempo (ms) | Primo risultato |
|---|---|---|---|---|---|
| "Country", Martello tower | 16 | 74.422 | 39.682 | 2-3,3 | paesi per debito estero, overlap 15 |
| male \| female | 2 | 80 | 62 | 0,07-0,2 | valori di riferimento degli esami del sangue, overlap 2 |
| anni 2001-2010 | 10 | 106.843 | 25.993 | 2,3-3,1 | National League Championship Series, overlap 10 |
| "Party", Lewisham Deptford | 8 | 793.545 | 359.277 | 8,8-10 | elezione suppletiva di Leeds Central 1999, overlap 8 |

**Nota a piè:** indice completo (550.271 tabelle, 2.297.528 colonne), k = 10, a caldo; tempi =
intervallo su 5 esecuzioni dopo un riscaldamento, sul portatile di Daniel e sul Mac di Gioia,
con gli stessi posting, candidati e classifiche; tutto offline.

**Fonte:** `docs/demo.md` (copione, link di riserva, misure).

**Discorso (circa 3 minuti, segue il copione di `docs/demo.md`):**
Cerco una tabella per pagina Wikipedia: Martello tower. Sotto ogni tabella ci sono le sue
colonne; clicco "Country", e i suoi 16 valori distinti diventano la query. La tabella stessa è
esclusa, se no troverebbe se stessa. La riga blu dice cosa ha fatto MergeList: 16 posting
list, settantaquattromila posting, quasi quarantamila colonne candidate, e su 2,3 milioni ha tenuto le prime 10
in circa 2 millisecondi. Sono buoni join: paesi per debito estero, capitali, codici postali,
valute. La colonna gialla è quella del join, in grassetto i valori in comune. Ora "male" e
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

**Riga:** MergeList è esatto ma legge sempre tutte le liste, e l'overlap non sa che cosa
significano i valori.

**Figura:** due colonne di punti.

| Limiti | Riuso |
|---|---|
| valori frequenti = liste lunghe: "turnout" sta in 341.967 colonne, la query Party legge 793.545 posting | un comando ricostruisce l'indice dall'archivio (66,8 s) |
| overlap alto senza significato: anni, sesso, partiti | `jts query` e la pagina della demo trovano le tabelle da integrare |
| join utili senza overlap: codici contro nomi, "00123" contro "123" | correttezza ricontrollabile con `jts verify` dopo ogni modifica |
| pareggi a overlap 1 (una query di un solo valore): si ordinano le chiavi di tutti i 341.967 candidati | |

**Nota a piè:** miglioramenti possibili, non fatti: ProbeSet / JOSIE (leggere solo un prefisso
delle liste), selezione della top-k con un heap, verifica dei primi candidati con un LLM (la
pipeline a due stadi del corso).

**Fonte:** `results/efficiency/e4.md` (query più lente, "turnout"); log D6 in `STATE.md`
(pareggi a overlap 1); `docs/demo.md`.

**Discorso (circa 50 s):**
Due limiti. Il primo è di efficienza: MergeList legge sempre ogni lista per intero, e i valori
come "turnout", nel 15% di tutte le colonne, costano anche quando la query ha un solo
valore. ProbeSet e JOSIE, nelle slide del corso, leggono solo un prefisso delle liste: è il
passo successivo naturale, non l'abbiamo fatto. Il secondo è di efficacia: l'overlap conta i
valori in comune, non il significato. Gli anni e il sesso danno overlap alti per caso; codici e
nomi della stessa cosa non si uniscono affatto. Per il progetto finale il sistema è pronto: un
comando ricostruisce l'indice dall'archivio, una ricerca dà le tabelle candidate, e i test di
correttezza si rilanciano dopo ogni modifica. Un secondo stadio, per esempio un LLM, potrebbe
poi scartare i join accidentali.
