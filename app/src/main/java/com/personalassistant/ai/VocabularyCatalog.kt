package com.personalassistant.ai

/**
 * Curated starter set of high-frequency Italian words for the A1-B2 ladder.
 * The list is intentionally compact for v1.0; entries are reviewed locally and
 * the catalog can grow without changing the learner's encrypted review history.
 */
object VocabularyCatalog {
    val entries: List<VocabularyCard> = buildList {
        fun word(level: VocabularyLevel, category: VocabularyCategory, italian: String, chinese: String,
                 example: String, part: String, rank: Int) {
            add(VocabularyCard(
                id = "cefr_${level.name}_${italian.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                italian = italian, chinese = chinese, example = example,
                createdAt = 0L, dueAt = 0L, intervalDays = 0, repetitions = 0,
                lapses = 0, easeFactor = 2.5, level = level.name, category = category.name,
                partOfSpeech = part, frequencyRank = rank, isCatalogEntry = true
            ))
        }
        // A1 — essential words for everyday situations.
        word(VocabularyLevel.A1,VocabularyCategory.DAILY,"casa","家","Abito in una casa piccola.","名词",1)
        word(VocabularyLevel.A1,VocabularyCategory.DAILY,"scuola","学校","La scuola è vicino a casa.","名词",2)
        word(VocabularyLevel.A1,VocabularyCategory.DAILY,"lavoro","工作","Oggi vado al lavoro.","名词",3)
        word(VocabularyLevel.A1,VocabularyCategory.DAILY,"acqua","水","Vorrei un bicchiere d'acqua.","名词",4)
        word(VocabularyLevel.A1,VocabularyCategory.DAILY,"tempo","时间；天气","Non ho molto tempo.","名词",5)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"essere","是；处于","Sono italiano.","动词",6)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"avere","有","Ho venticinque anni.","动词",7)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"fare","做；制作","Che cosa fai oggi?","动词",8)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"andare","去","Vado al supermercato.","动词",9)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"volere","想要","Vorrei un caffè.","动词",10)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"amico","朋友（男）","Marco è un mio amico.","名词",11)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"famiglia","家庭","La mia famiglia è grande.","名词",12)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"giorno","天；日子","Buona giornata!","名词",13)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"città","城市","Bologna è una bella città.","名词",14)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"numero","号码；数字","Qual è il tuo numero?","名词",15)
        word(VocabularyLevel.A1,VocabularyCategory.ADJECTIVES,"bello","漂亮的；好的","È una bella giornata.","形容词",16)
        word(VocabularyLevel.A1,VocabularyCategory.ADJECTIVES,"grande","大的","Ho una famiglia grande.","形容词",17)
        word(VocabularyLevel.A1,VocabularyCategory.ADJECTIVES,"piccolo","小的","Vorrei un tavolo piccolo.","形容词",18)
        word(VocabularyLevel.A1,VocabularyCategory.ADVERBS,"oggi","今天","Oggi lavoro.","副词",19)
        word(VocabularyLevel.A1,VocabularyCategory.ADVERBS,"sempre","总是","Prendo sempre il caffè.","副词",20)
        word(VocabularyLevel.A1,VocabularyCategory.CONNECTORS,"ma","但是","Vorrei venire, ma lavoro.","连词",21)
        word(VocabularyLevel.A1,VocabularyCategory.CONNECTORS,"perché","因为；为什么","Studio perché mi piace l'italiano.","连词",22)
        word(VocabularyLevel.A1,VocabularyCategory.PREPOSITIONS,"con","和；用","Vado con un amico.","介词",23)
        word(VocabularyLevel.A1,VocabularyCategory.PREPOSITIONS,"senza","没有","Un caffè senza zucchero.","介词",24)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"uomo","男人；人","Quell'uomo è mio padre.","名词",25)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"donna","女人","La donna parla italiano.","名词",26)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"libro","书","Leggo un libro.","名词",27)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"pane","面包","Compro il pane.","名词",28)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"ristorante","餐厅","Il ristorante è aperto.","名词",29)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"negozio","商店","Il negozio è chiuso.","名词",30)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"mattina","早晨","Lavoro di mattina.","名词",31)
        word(VocabularyLevel.A1,VocabularyCategory.NOUNS,"sera","晚上","Ci vediamo questa sera.","名词",32)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"parlare","说话","Parlo un po' italiano.","动词",33)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"mangiare","吃","Mi piace mangiare la pasta.","动词",34)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"prendere","拿；乘坐；点（餐）","Prendo un caffè.","动词",35)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"vedere","看见","Ci vediamo domani.","动词",36)
        word(VocabularyLevel.A1,VocabularyCategory.VERBS,"vivere","生活；居住","Vivo in Italia.","动词",37)
        word(VocabularyLevel.A1,VocabularyCategory.ADJECTIVES,"buono","好的；美味的","Questo pane è buono.","形容词",38)
        word(VocabularyLevel.A1,VocabularyCategory.ADJECTIVES,"nuovo","新的","Ho un telefono nuovo.","形容词",39)
        word(VocabularyLevel.A1,VocabularyCategory.ADVERBS,"qui","这里","Abito qui vicino.","副词",40)
        // A2 — daily tasks, travel and simple explanations.
        word(VocabularyLevel.A2,VocabularyCategory.DAILY,"appuntamento","预约；约会","Ho un appuntamento alle dieci.","名词",1)
        word(VocabularyLevel.A2,VocabularyCategory.DAILY,"biglietto","票；车票","Vorrei un biglietto per Roma.","名词",2)
        word(VocabularyLevel.A2,VocabularyCategory.DAILY,"spesa","采购；买菜","Devo fare la spesa.","名词",3)
        word(VocabularyLevel.A2,VocabularyCategory.VERBS,"scegliere","选择","Puoi scegliere il tavolo.","动词",4)
        word(VocabularyLevel.A2,VocabularyCategory.VERBS,"riuscire","能够做到","Non riesco a trovare la strada.","动词",5)
        word(VocabularyLevel.A2,VocabularyCategory.VERBS,"prenotare","预订","Vorrei prenotare una camera.","动词",6)
        word(VocabularyLevel.A2,VocabularyCategory.VERBS,"servire","需要；服务","Mi serve una penna.","动词",7)
        word(VocabularyLevel.A2,VocabularyCategory.NOUNS,"quartiere","街区","Abito in un quartiere tranquillo.","名词",8)
        word(VocabularyLevel.A2,VocabularyCategory.NOUNS,"fermata","车站；停靠点","La fermata è qui vicino.","名词",9)
        word(VocabularyLevel.A2,VocabularyCategory.ADJECTIVES,"comodo","方便的；舒适的","Questo orario è comodo.","形容词",10)
        word(VocabularyLevel.A2,VocabularyCategory.ADJECTIVES,"necessario","必要的","È necessario il documento.","形容词",11)
        word(VocabularyLevel.A2,VocabularyCategory.ADVERBS,"abbastanza","相当；足够","Parlo abbastanza bene.","副词",12)
        word(VocabularyLevel.A2,VocabularyCategory.ADVERBS,"spesso","经常","Vado spesso al mercato.","副词",13)
        word(VocabularyLevel.A2,VocabularyCategory.CONNECTORS,"quindi","所以","Sono stanco, quindi resto a casa.","连词",14)
        word(VocabularyLevel.A2,VocabularyCategory.CONNECTORS,"mentre","当……时；而","Ascolto musica mentre cucino.","连词",15)
        word(VocabularyLevel.A2,VocabularyCategory.PREPOSITIONS,"durante","在……期间","Durante il viaggio ho letto.","介词",16)
        // B1 — opinions, plans and practical problem-solving.
        word(VocabularyLevel.B1,VocabularyCategory.DAILY,"esperienza","经历；经验","È stata una bella esperienza.","名词",1)
        word(VocabularyLevel.B1,VocabularyCategory.DAILY,"abitudine","习惯","È una buona abitudine.","名词",2)
        word(VocabularyLevel.B1,VocabularyCategory.VERBS,"accorgersi","注意到；察觉","Mi sono accorto dell'errore.","动词",3)
        word(VocabularyLevel.B1,VocabularyCategory.VERBS,"evitare","避免","Cerco di evitare il traffico.","动词",4)
        word(VocabularyLevel.B1,VocabularyCategory.VERBS,"dipendere","取决于","Dipende dal tempo.","动词",5)
        word(VocabularyLevel.B1,VocabularyCategory.VERBS,"migliorare","改善；提高","Voglio migliorare il mio italiano.","动词",6)
        word(VocabularyLevel.B1,VocabularyCategory.NOUNS,"rapporto","关系；联系","Abbiamo un buon rapporto.","名词",7)
        word(VocabularyLevel.B1,VocabularyCategory.NOUNS,"vantaggio","优势；好处","Questo è un grande vantaggio.","名词",8)
        word(VocabularyLevel.B1,VocabularyCategory.ADJECTIVES,"consapevole","意识到的","Sono consapevole del problema.","形容词",9)
        word(VocabularyLevel.B1,VocabularyCategory.ADJECTIVES,"affidabile","可靠的","È una persona affidabile.","形容词",10)
        word(VocabularyLevel.B1,VocabularyCategory.ADVERBS,"inoltre","此外","Inoltre, vorrei fare una domanda.","副词",11)
        word(VocabularyLevel.B1,VocabularyCategory.ADVERBS,"tuttavia","然而","È difficile, tuttavia è possibile.","副词",12)
        word(VocabularyLevel.B1,VocabularyCategory.CONNECTORS,"nonostante","尽管","Nonostante la pioggia, usciamo.","连词",13)
        word(VocabularyLevel.B1,VocabularyCategory.CONNECTORS,"invece","相反；而","Io preferisco il tè, lui invece il caffè.","连接副词",14)
        word(VocabularyLevel.B1,VocabularyCategory.EXPRESSIONS,"rendersi conto","意识到","Mi rendo conto della situazione.","固定表达",15)
        // B2 — nuanced language for discussion and formal contexts.
        word(VocabularyLevel.B2,VocabularyCategory.DAILY,"circostanza","情况；环境","In queste circostanze è meglio aspettare.","名词",1)
        word(VocabularyLevel.B2,VocabularyCategory.DAILY,"atteggiamento","态度","Apprezzo il tuo atteggiamento positivo.","名词",2)
        word(VocabularyLevel.B2,VocabularyCategory.VERBS,"affrontare","面对；处理","Dobbiamo affrontare il problema.","动词",3)
        word(VocabularyLevel.B2,VocabularyCategory.VERBS,"sostenere","支持；主张","Sostengo questa proposta.","动词",4)
        word(VocabularyLevel.B2,VocabularyCategory.VERBS,"presupporre","预先假定","La decisione presuppone un accordo.","动词",5)
        word(VocabularyLevel.B2,VocabularyCategory.NOUNS,"consapevolezza","意识；认识","Serve maggiore consapevolezza.","名词",6)
        word(VocabularyLevel.B2,VocabularyCategory.NOUNS,"sviluppo","发展","Lo sviluppo richiede tempo.","名词",7)
        word(VocabularyLevel.B2,VocabularyCategory.ADJECTIVES,"significativo","显著的；有意义的","È stato un cambiamento significativo.","形容词",8)
        word(VocabularyLevel.B2,VocabularyCategory.ADJECTIVES,"controverso","有争议的","È un argomento controverso.","形容词",9)
        word(VocabularyLevel.B2,VocabularyCategory.ADVERBS,"sostanzialmente","基本上；实质上","Sostanzialmente sono d'accordo.","副词",10)
        word(VocabularyLevel.B2,VocabularyCategory.ADVERBS,"altrimenti","否则；另外","Dobbiamo partire, altrimenti faremo tardi.","副词",11)
        word(VocabularyLevel.B2,VocabularyCategory.CONNECTORS,"sebbene","虽然；尽管","Sebbene sia tardi, continuo a studiare.","连词",12)
        word(VocabularyLevel.B2,VocabularyCategory.CONNECTORS,"purché","只要","Puoi venire, purché tu avvisi prima.","连词",13)
        word(VocabularyLevel.B2,VocabularyCategory.EXPRESSIONS,"a prescindere da","不论；不管","A prescindere dal risultato, continuerò.","固定表达",14)
    }
}
