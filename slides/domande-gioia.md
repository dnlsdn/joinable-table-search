# Domande probabili sulla parte di Gioia (sistema, sfide tecniche, demo)

Risposte corte, da dire a voce. I numeri dell'indice vengono dall'indice completo ricostruito
l'11 dicembre 2026 dopo #12 (log G4 di `STATE.md`, `results/efficiency/e4.md`); quelli della
demo da `docs/demo.md`; quelli del formato da `docs/dataset-format.md`.

## L'algoritmo

1. **Che cos'è una posting list, nel vostro indice?**
   Per ogni valore distinto normalizzato, l'elenco delle colonne che lo contengono. Un valore
   è un termine del campo `value`, una colonna è un documento Lucene: la posting list di
   "spain" sono i documenti, cioè le colonne, in cui compare "spain". La sua lunghezza è il
   numero di colonne che contengono quel valore: per "turnout" 341.967.

2. **Che cosa contiene `set2count` alla fine di una query?**
   Per ogni colonna incontrata, quanti valori della query contiene: cioè |Q ∩ X|, l'overlap.
   Ogni valore di Q si legge una volta sola e una colonna compare al massimo una volta nella
   sua lista, quindi ogni +1 è un valore in comune. Le colonne mai incontrate hanno overlap 0
   e non sono candidate.

3. **Perché MergeList legge ogni lista per intero?**
   Perché l'overlap di una colonna è esatto solo dopo aver visto tutte le liste dei valori
   della query: se mi fermassi prima, una colonna che compare in fondo alle liste avrebbe un
   conteggio troppo basso. Leggere solo un prefisso è l'idea di ProbeSet e JOSIE, che però
   servono limiti superiori sui conteggi per sapere quando fermarsi. Noi non l'abbiamo fatto.

4. **Perché il costo cresce con la lunghezza delle liste e non con il numero di valori?**
   Il lavoro è un +1 per ogni posting letto: il costo è la somma delle lunghezze delle liste
   dei valori della query, il modello della slide 24. Un solo valore frequente ("turnout")
   costa più di cento valori rari. Daniel lo misura in E4: tempo = 0,33 ms + 15 ns per
   posting, R² 0,85; contro il numero di valori R² 0,008. Nella demo: la query Party ha 8
   valori e 793.545 posting, quella Country 16 valori e 74.422 posting, e la prima è 4-5
   volte più lenta.

5. **Perché l'overlap e non la Jaccard?**
   La Jaccard |Q ∩ X| / |Q ∪ X| penalizza le colonne grandi: un elenco di tutti i paesi del
   mondo contiene tutta la mia colonna di 16 paesi, ma la Jaccard è bassa perché l'unione è
   grande. Per un join mi interessa quanti miei valori trovano un corrispondente, e questo è
   l'overlap, che non dipende da |X|. È la misura del corso. In E7 Fabio prova come variante il
   riordino dei primi 100 con la Jaccard.

6. **Perché non usate il punteggio di Lucene o una BooleanQuery?**
   Il compito era implementare MergeList: la nostra classe legge le posting list con le API di
   basso livello (`TermsEnum.seekExact`, `PostingsEnum`) e conta da sé. La BooleanQuery la usa
   Daniel come oracolo indipendente: se usassimo lo stesso meccanismo, il confronto non
   proverebbe niente. In più MergeList è più veloce: sull'indice intero BooleanQuery ha un p95
   di 98 ms contro 8,7 (E5).

## Il sistema

7. **Perché un documento per colonna e solo le occorrenze (DOCS)?**
   Il corso tratta ogni colonna come un insieme di valori, e MergeList chiede solo "quali
   colonne contengono questo valore". Frequenze e posizioni non servono (in un insieme non ci
   sono ripetizioni) e occuperebbero spazio; anche le norme e il valore salvato sono tolti. Il
   risultato: 2.297.528 documenti, 9.161.484 termini, 24.892.563 posting, 295 MB.

8. **Perché un solo segmento?**
   L'indice si costruisce una volta e non si aggiorna mai. Con un solo segmento ogni valore
   della query si cerca in un solo dizionario e si legge una sola lista; con più segmenti la
   stessa lista sarebbe divisa in pezzi da cercare uno per uno. L'unione dei segmenti costa
   qualche secondo alla fine della costruzione.

9. **Come mostrate la tabella candidata nella demo?**
   Un secondo indice Lucene, separato, con un documento per tabella che contiene la tabella in
   JSON compatto (396 MB). Ripetere la tabella in ogni documento colonna sarebbe stato circa 4
   volte più grande; rileggere l'archivio a ogni ricerca troppo lento. Con l'id della tabella
   la si ritrova in pochi millisecondi. Serve anche a trasformare la chiave di una colonna nei
   suoi valori, quando la query è una colonna.

10. **Come avete letto 15 GB su un portatile da 8 GB?**
    Senza estrarli: il reader di Daniel decomprime gzip e tar al volo e legge il JSON con un
    parser streaming, una tabella alla volta; una passata intera richiede 42 secondi.
    L'indicizzazione usa un buffer di 256 MB e un solo commit, con un picco di circa 1,5 GB, e
    tutto gira con heap di 3 GB. Su disco: 1 GB di archivio e 0,7 GB di indice.

11. **Come normalizzate, e perché è importante?**
    Una funzione sola, applicata sia alle celle quando indicizziamo sia ai valori della query:
    Unicode NFKC, minuscole, spazi compattati, marcatori delle icone tolti, e 10 segnaposto
    ("-", "—", "n/a", "?", "unknown", ...) resi nulli. I segnaposto li abbiamo scelti sul
    campione: significano "mancante" e compaiono in almeno 5 tabelle diverse; "vacant" o "x"
    invece restano valori. Senza normalizzazione "Spain" e "spain " non si unirebbero; senza i
    nulli, tutte le tabelle con un trattino si unirebbero tra loro.

12. **Che cosa era il problema delle bandiere?**
    Le icone delle bandiere lasciano nel testo la loro dimensione: "23x15px Spain". Il 7,9%
    delle celle non vuote del campione ne aveva una. Così "23x15px spain" e "spain" erano
    valori diversi, e una colonna di paesi con bandiere si univa solo ad altre colonne con
    bandiere. L'abbiamo visto provando `jts query`; Daniel ha corretto il normalizzatore e
    tutti abbiamo ricostruito l'indice. La query Country di Martello tower è passata da 14.415
    a 74.422 posting letti, e ora trova gli elenchi di paesi.

13. **Che cosa fate con i pareggi?**
    La definizione del corso, con un pareggio al k-esimo posto, accetta più risposte. Noi
    restituiamo sempre esattamente k colonne: overlap decrescente e, a parità, chiave della
    colonna crescente come stringa. Così due implementazioni corrette danno la stessa lista e
    i confronti di correttezza sono esatti. Nel confronto E2 un pareggio cade a cavallo del
    k-esimo posto 3.701 volte.

14. **Perché escludete la tabella della query?**
    Una colonna usata come query si troverebbe da sola con overlap pieno, e le sue colonne
    sorelle della stessa tabella spesso condividono valori: non sono tabelle "altre" con cui
    fare un join. Le loro posting si leggono (e si contano nel costo) ma non diventano
    candidate. Con una lista di valori scritta a mano non si esclude niente.

15. **Come sapete che il vostro codice, non solo MergeList, è corretto?**
    Ogni parte ha un controllo indipendente. L'indice: per ogni valore la posting list è uguale
    a un indice invertito costruito in Java semplice dalle stesse colonne, sul campione intero.
    MergeList: le risposte a mano di Daniel, 600 query contro una forza bruta, poi E1-E3. La
    pagina della demo: un test che fa vere richieste HTTP e confronta la classifica mostrata
    con quella calcolata a mano. E ogni test l'abbiamo provato contro copie rotte del codice:
    se non le scopre, il test non vale.

## Demo e limiti

16. **Nella demo i primi risultati sono join utili?**
    Dipende dalla query. Per i paesi sì: debito estero, capitali, codici. Per "male" e
    "female" no: esami del sangue. Per gli anni 2001-2010 overlap perfetto, 10 su 10, con il
    baseball, e nessuna relazione. L'overlap conta i valori in comune, non il significato:
    quanto spesso i primi risultati sono utili lo misura Fabio in E6-E7.

17. **Che cosa migliorereste?**
    L'efficienza sui valori frequenti, con il filtro sui prefissi di ProbeSet o JOSIE; la
    selezione della top-k con un heap, perché nei pareggi a overlap 1 oggi si ordinano tutti i
    candidati; e un secondo stadio, per esempio un LLM, che scarti i join accidentali, come
    nella pipeline a due stadi del corso. Nessuna di queste cose è stata fatta.
