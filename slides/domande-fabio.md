# Domande probabili sulla parte di Fabio (dataset ed efficacia)

Risposte corte, da dire a voce. Numeri del dataset da `results/dataset/summary.md` (archivio
intero, dopo la issue #12); numeri dell'efficacia da `evaluation/` e da
`results/effectiveness/effectiveness.md` (F5, giudizi completi, 12 dicembre).

## Dataset

1. **Come avete letto un archivio di 15 GB su un portatile?**
   Senza estrarlo: il lettore decomprime il gzip e legge il JSON come un flusso, una tabella
   alla volta. Una sola passata (`jts stats`, circa 3 minuti) scrive una riga per tabella e una
   per colonna in due CSV; grafici e tabelle vengono da quei CSV con Python.

2. **Come sapete che le statistiche sono giuste?**
   Le abbiamo ricalcolate sul campione di 5.000 tabelle con uno script Python separato, che
   rilegge le tabelle e conta da solo, senza usare il codice Java: 0 differenze. In più i
   test Java controllano ogni numero dei CSV su 3 tabelle scritte a mano, con i valori contati
   a mano. Sull'archivio intero i totali coincidono con l'indice di Gioia (9.161.484 valori
   distinti, 24.892.563 posting).

3. **Cosa considerate un valore nullo?**
   Una cella vuota o un segnaposto come `-` o `n/a`, con la stessa definizione del Normalizer
   che usa l'indice. Sono il 13,0% delle celle di dati: 10,5% vuote, il resto segnaposto.
   Media 9,62 per tabella, ma mediana 1: il 45,8% delle tabelle non ne ha nessuna.

4. **Perché usate scale logaritmiche?**
   Perché le distribuzioni hanno una coda lunga: la mediana delle righe è 9 ma il massimo è
   6.101. Su scala lineare si vedrebbe una sola barra alta; in scala log-log la coda diventa
   quasi una retta e si leggono sia le tabelle piccole sia quelle enormi.

5. **Perché media e mediana sono così diverse?**
   Coda lunga: poche tabelle molto grandi tirano su la media (17,16 righe) mentre la metà delle
   tabelle ha al massimo 9 righe. Per questo diamo sempre anche la mediana.

6. **Cosa c'entrano le statistiche con MergeList?**
   La frequenza di un valore (in quante colonne compare) è la lunghezza della sua posting list.
   Il 78,8% dei valori è in una sola colonna, ma 920 valori sono in almeno 1.000 colonne e
   fanno il 21,2% dei posting: una query con "turnout" (341.967 colonne) legge una lista
   enorme. È il costo misurato da Daniel in E4. E le colonne corte (mediana 6 valori distinti)
   spiegano perché quasi tutte le query sono veloci.

7. **Perché i valori più frequenti sono "turnout", "majority", "swing"?**
   Sono le righe di riepilogo in fondo alle tabelle elettorali inglesi, che sono moltissime:
   una pagina sola ha 586 tabelle, una per collegio, e le intestazioni più comuni dell'archivio
   sono party, candidate, votes. Il reader non le distingue dalle righe di dati (non c'è
   una regola documentata per farlo), quindi entrano negli insiemi: è uno dei limiti che
   vediamo nell'efficacia.

8. **Cosa vuol dire "Italia, Italia, Italia"?**
   Colonne che ripetono lo stesso valore: unicità (valori distinti / celle piene) al massimo
   0,5. Sono il 17,5% delle colonne; il 56,5% invece ha tutti i valori diversi. Le prime sono
   categorie (partito, nazione, competizione) e producono sovrapposizioni casuali.

## Efficacia

9. **Come avete scelto le 25 query?**
   Tre strati con regole fisse sulle statistiche di ogni colonna: entità (colonna chiave, testo,
   quasi tutti valori diversi), categoriche (testo, valori ripetuti), numeriche (almeno l'80% di
   numeri); almeno 5 valori distinti. In ogni strato ordine casuale con seed 42, e si prende la
   prima colonna che ha almeno 10 risultati, una per pagina. 10 entità, 8 categoriche, 7
   numeriche. Tutto riproducibile con un comando e ricontrollato da uno script separato.

10. **Il filtro "almeno 10 risultati" non vi favorisce?**
    Sì, e lo diciamo: toglie le colonne con valori rari (8 su 58 provate). Il nostro P@k
    descrive le query che hanno colonne con cui fare join, non tutte le colonne. L'abbiamo
    scelto perché P@10 sia sempre definito.

11. **Quando un risultato è "utile"?**
    Quando il join collega le stesse entità reali e porta almeno un attributo nuovo. Non è
    utile se i valori coincidono per caso (anni, voti, numeri piccoli), se moltiplica righe
    senza senso (due colonne categoriche di elezioni diverse), se è una copia della tabella, o
    se sono omonimi. Le regole sono in `evaluation/guidelines.md`.

12. **Cos'è il pooling e perché lo usate?**
    Non possiamo giudicare tutte le colonne dell'archivio. Giudichiamo l'unione dei primi 10
    risultati dei tre sistemi confrontati (MergeList, filtro, Jaccard): 413 coppie. Una coppia
    che nessun sistema mette nei primi 10 non serve a calcolare P@10 di nessuno.

13. **Cos'è P@k?**
    La quota di risultati utili tra i primi k: se 3 dei primi 5 sono utili, P@5 = 0,6. Si fa la
    media sulle query. P@1 dice se il primo risultato è buono, P@10 guarda tutta la lista.

14. **Cos'è il kappa di Cohen e perché non basta la percentuale di accordo?**
    Due giudici d'accordo spesso possono esserlo per caso, soprattutto se quasi tutto è 0.
    Kappa = (accordo osservato - accordo atteso per caso) / (1 - accordo atteso per caso): 1 è
    accordo perfetto, 0 è come tirare a caso. Lo calcoliamo su 83 coppie giudicate da due
    persone: 82 d'accordo, accordo osservato 0,988, atteso per caso 0,654, kappa 0,965. Per
    coppia di giudici: 1,00, 0,87 e 1,00; l'unico disaccordo è P124 (Fabio 0, Gioia 1: una
    nuotatrice, "risultati in altre gare"). Il valore è sovrastimato perché tutti hanno
    confermato i suggerimenti di Claude.

15. **Claude ha proposto i giudizi: non sono giudizi di Claude?**
    Claude ha scritto un suggerimento con una riga di motivo; ogni giudizio è stato confermato
    o cambiato da una persona, che vedeva le due tabelle e non sapeva quale sistema le aveva
    trovate. Nei 161 giudizi di Fabio, 5 sono diversi dal suggerimento. Il rischio di farsi
    influenzare c'è e lo diciamo; il kappa tra due persone lo misura in parte.

16. **Perché molto overlap non vuol dire un buon join?**
    Perché contare valori uguali non guarda il significato. Esempi veri: una colonna di punti da
    0 a 12 ha come primi 10 risultati la tabella ASCII, i numeri ebraici e i fusi orari; i
    candidati di un'elezione si legano ad altri collegi solo tramite "majority" e "turnout"; la
    regina Alberta porta alle montagne dell'Alberta. MergeList è corretto: il limite è la
    misura dell'overlap.

17. **Come potreste migliorare l'efficacia?**
    Le varianti di E7: togliere i candidati numerici o con meno di 3 valori, e riordinare i
    primi 100 per Jaccard. Risultato: nessuna delle due migliora P@5 (0,304 il filtro, 0,288
    Jaccard, contro 0,304). Servirebbe una seconda fase più costosa che verifica i candidati,
    per esempio con un LLM, come proposto a lezione, oppure riconoscere le righe di riepilogo
    ("turnout", "majority") e toglierle dagli insiemi.

18. **Il filtro funziona per le query numeriche?**
    No: toglie proprio i candidati numerici, quindi per 6 query numeriche su 7 non lascia
    nessun risultato (Q22 ne ha 5). È un filtro pensato per le colonne di testo. In P@k i posti
    mancanti contano come non utili (lista vuota: 0): con un'altra regola il risultato non
    cambierebbe, perché MergeList sulle numeriche ha comunque P@k = 0. Sulle query Q01-Q18
    invece il filtro restituisce esattamente gli stessi primi 10 di MergeList.

19. **Perché un test di randomizzazione e non un t-test?**
    Con 25 query i P@5 non sono normali. Il test appaiato scambia a caso, query per query,
    il risultato dei due sistemi molte volte e guarda quanto spesso la differenza è grande come
    quella osservata: non assume nessuna distribuzione.

## Risultati di E6-E7

20. **Qual è il risultato principale?**
    Tra i primi cinque risultati di MergeList il 30% è un join utile (P@5 = 0,304 su 25 query,
    P@1 0,32, P@10 0,29). Dipende dallo strato: entità 0,46, categoriche 0,375, numeriche 0.
    Funziona quando la colonna contiene nomi di entità (club, politici, eventi), non funziona
    sui numeri.

21. **0,30 è tanto o poco?**
    Non c'è un altro sistema esterno con cui confrontarlo; lo leggiamo per strato e per query.
    Le query sono quasi tutto o niente: 6 hanno P@5 = 1 (Q05, Q07, Q08, Q11, Q13, Q18), 15
    hanno P@5 = 0 (tutte le 7 numeriche, 5 categoriche, 3 entità). Quindi la media 0,30 non
    descrive una query tipica: dice che circa una query su quattro va benissimo e più di metà
    non trova niente di utile tra i primi cinque.

22. **Perché le query numeriche hanno P@k = 0?**
    Anni, voti, punti da 0 a 12 compaiono in centinaia di migliaia di colonne che non c'entrano
    (tabella ASCII, fusi orari, laghi del Minnesota). L'overlap è alto ma casuale. Nel pool
    nessuna delle 137 coppie numeriche è stata giudicata utile.

23. **Con 25 query i numeri sono affidabili?**
    Sono indicativi. L'intervallo bootstrap al 95% di P@5 complessivo va da 0,14 a 0,47; per
    strato (7-10 query) è ancora più largo. Per questo diamo gli intervalli e un test di
    significatività invece di dire "Jaccard è peggio".

24. **Perché Jaccard non aiuta, se cambia tanta parte della lista?**
    Dei suoi primi 10, solo 92 coppie su 250 sono anche nei primi 10 di MergeList, ma i
    candidati nuovi sono utili o inutili come quelli vecchi. P@5 cambia solo in due query di
    entità, Q01 e Q04, e in entrambe perde un risultato utile: 0,304 diventa 0,288. Il test
    esatto su due differenze dello stesso segno dà p = 0,5: nessuna differenza dimostrata.
    In Q01 il candidato utile perso è una colonna grande (351 valori, 9 in comune) che Jaccard
    spinge fuori dai suoi primi 10; in Q04 salgono colonne piccole (5 valori, 3 in
    comune) sopra una utile con 4 valori in comune su 13. Jaccard premia le colonne piccole,
    non quelle con lo stesso significato.

25. **Come funziona il test di randomizzazione nel vostro caso?**
    Per ogni query si può scambiare il P@5 dei due sistemi. Le query con differenza zero non
    contano; Jaccard differisce solo su 2 query, quindi ci sono 2^2 = 4 scambi possibili, e 2
    danno una differenza grande almeno quanto quella osservata (in valore assoluto): p = 2/4 =
    0,5. È un test esatto, non serve simulare.

26. **Cosa diresti al professore come conclusione dell'efficacia?**
    MergeList è corretto e veloce, ma l'overlap da solo non basta: trova join utili per colonne
    di entità e quasi mai per colonne numeriche o con valori di riepilogo. Filtri semplici e
    Jaccard non cambiano il risultato; serve una seconda fase che guardi il significato.
