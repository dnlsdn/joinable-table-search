# Domande probabili sulla parte di Daniel (correttezza ed efficienza)

Risposte corte, da dire a voce. Ogni numero viene da `results/correctness/` o
`results/efficiency/` (run del 10 dicembre 2026, MacBook Air 8 GB, heap 3 GB).

## Correttezza

1. **Come fate a sapere che MergeList è corretto, se il codice l'ha scritto un LLM?**
   Lo confrontiamo con risposte ottenute senza il suo codice: a mano (E1, 18 casi), con due
   oracoli indipendenti (E2, forza bruta e BooleanQuery di Lucene, 8.000 confronti) e con una
   forza bruta che legge l'archivio grezzo senza indice (E3, 1.500 confronti). Sempre identici,
   ordine e contatori compresi. E il mutation check mostra che il confronto vede gli errori.

2. **Perché proprio quei due oracoli?**
   Devono sbagliare in modo diverso da MergeList. La forza bruta non usa l'indice: tiene ogni
   colonna in memoria e calcola l'intersezione con un HashSet, è lenta ma ovviamente giusta. La
   BooleanQuery usa l'indice ma il motore di Lucene, non il nostro: una clausola per valore,
   ognuna vale 1, quindi il punteggio di una colonna è il suo overlap. Un errore di MergeList
   difficilmente si ripete identico in tutti e due.

3. **Come avete costruito le tabelle fatte a mano?**
   35 tabelle CSV in `data/toy/`, 18 casi: l'esempio delle slide (Roma, La Spezia, Milano,
   Vienna), gli esercizi 1 e 2, normalizzazione e duplicati, celle vuote e segnaposto,
   esclusione della tabella della query, pareggi decisi dalla chiave, numeri, valori assenti,
   k più grande delle candidate. Le risposte le abbiamo calcolate a mano e scritte con il
   ragionamento prima di avere MergeList; uno script Python le ricontrolla.

4. **"Tutto identico" non potrebbe voler dire che il test non controlla niente?**
   È il motivo del mutation check: sei copie di MergeList con un errore ciascuna (lista fermata
   un posting prima, niente spareggio, niente esclusione, valore contato due volte, contatori
   non azzerati, soglia sbagliata di uno). La copia fedele passa, le sei sbagliate sono tutte
   scoperte, da 123 a 2.000 query su 2.000.

5. **Perché alcuni errori li scoprono poche query?**
   Perché si vedono solo in casi rari. La soglia sbagliata di uno si ferma a k-1 colonne: cambia
   la lista solo quando la k-esima ha un overlap più basso di tutte quelle prima (123 query su
   2.000); se c'è un pareggio entra lo stesso. Lo spareggio sbagliato fa il contrario: si vede
   solo con i pareggi (1.225 query). Per questo usiamo quattro valori di k e query sintetiche
   costruite per creare pareggi: nel campione 3.701 pareggi a cavallo del k-esimo posto.

6. **Che cosa hanno in comune MergeList e i vostri riferimenti? Lì un errore non lo vedreste.**
   Solo la lettura e la normalizzazione delle tabelle: l'indice è costruito con quelle, e
   anche E3 rilegge l'archivio con lo stesso lettore. Quella parte l'abbiamo controllata a parte
   (D1) con una ricostruzione indipendente in Python del campione. È il limite onesto di E3.

7. **Perché E3, se E2 era già tutto giusto?**
   Il campione ha 5.000 tabelle: le liste lunghe dell'archivio vero (fino a 342.000 colonne
   per "turnout") non ci sono. E3 usa l'indice completo, 2.297.528 colonne, 500 query a caso, e
   ricalcola ogni overlap dai dati grezzi in una passata: 21.035 risultati ricontrollati, nessuna
   differenza.

8. **Come gestite i pareggi?**
   Il contratto dice: overlap decrescente, a parità chiave della colonna crescente
   (`tableId#indice`). Così la top-k è deterministica e confrontabile riga per riga con gli
   oracoli; senza una regola fissa due metodi giusti potrebbero dare liste diverse.

## Efficienza

9. **Come avete misurato i tempi?**
   Tempo di una chiamata `search`. Un giro di riscaldamento non registrato (la JVM compila il
   codice alle prime esecuzioni), poi 5 ripetizioni in ordine casuale; per ogni query la
   mediana delle 5, poi mediana e 95esimo percentile per gruppo. La variazione tipica tra le
   ripetizioni è 10-20%. Seed fissi, un comando per esperimento.

10. **Perché mediana e p95 e non la media?**
    I tempi sono molto asimmetrici: quasi tutte le query sotto il millisecondo (71% sotto 1 ms),
    poche fino a 16 ms. La media sarebbe tirata dalle poche lente; la mediana dice la query
    tipica, il p95 quanto aspetta il caso peggiore quasi sempre.

11. **Che cosa dice il modello di costo?**
    MergeList legge per intero la lista di ogni valore della query, quindi il costo è la somma
    delle lunghezze: i posting letti. Retta dei minimi quadrati sulle 800 query: 0,33 ms + 15 ns
    per posting, R² 0,85. Contro il numero di valori della query R² 0,008: non spiega niente.

12. **Perché le query con un valore solo sono tra le più lente?**
    Dipende da quale valore. "turnout" sta in 342.000 colonne: una query con quel solo valore
    legge 342.000 posting e fa 15 ms. 920 valori, lo 0,01% dei 9,16 milioni, sono il 98% dei
    posting letti da tutto il carico. È la distribuzione a coda lunga delle frequenze che
    mostra Fabio.

13. **Nel grafico ci sono punti molto sopra la retta: perché?**
    Sono le query con "turnout". Con un solo valore tutte le 342.000 candidate hanno overlap 1,
    cioè pareggiano col k-esimo posto: MergeList deve costruire la chiave di ognuna e ordinarle
    tutte per applicare lo spareggio. Il risultato è giusto, ma costa più dei soli posting.
    Infatti aggiungendo le candidate al modello l'R² sale solo a 0,87: è un effetto di poche
    query. Si potrebbe evitare con una selezione a heap delle prime k invece di un ordinamento.
    (Controllo fatto l'11/12 su `e4-queries.csv` e sul codice di `topK`.)

14. **Perché MergeList è più veloce di BooleanQuery, se leggono gli stessi posting?**
    Stessa risposta, stessi posting letti. BooleanQuery passa per il motore generale di Lucene
    (iteratori sulle liste, calcolo del punteggio, un collector che raccoglie ogni colonna
    trovata), pensato per qualsiasi query. MergeList fa solo un incremento in un array per
    posting. Non abbiamo misurato a parte dove BooleanQuery perde il tempo. Sull'indice intero: mediana 0,31 contro
    0,74 ms, p95 8,7 contro 98 ms.

15. **Come cresce con i dati? E l'indice?**
    Indici sul 10, 25, 50, 100% delle tabelle (annidati, stesse 200 query): liste circa 10
    volte più lunghe, MergeList da 0,19 a 0,31 ms di mediana e da 1,8 a 8,7 ms di p95. Indice
    delle colonne da 37 a 295 MB, costruzione da 6 a 55 s più 48 s di lettura dell'archivio
    (uguale per tutte le frazioni, perché bisogna leggere ogni tabella per estrarle).

16. **Limiti delle vostre misure?**
    Una sola macchina (MacBook Air 8 GB), cache calda dopo il riscaldamento, una sola
    costruzione per frazione in E5 (senza ripetizioni), forza bruta solo sul 10% perché tiene
    tutte le colonne in memoria. Il tempo misurato è solo la ricerca, non l'apertura
    dell'indice (6,9 s sull'indice intero) né la visualizzazione delle tabelle.
