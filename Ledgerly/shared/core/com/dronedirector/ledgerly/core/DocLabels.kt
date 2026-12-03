package com.dronedirector.ledgerly.core

/** Words printed on invoices, quotes, proposals and credit notes, in English, Danish and Faroese. */
object DocLabels {
    val languages = listOf("en" to "English", "da" to "Dansk", "fo" to "Føroyskt")

    private val t: Map<String, Pair<String, String>> = mapOf(
        "INVOICE" to ("FAKTURA" to "ROKNING"),
        "QUOTE" to ("TILBUD" to "TILBOÐ"),
        "PROPOSAL" to ("FORSLAG" to "UPPSKOT"),
        "CREDIT NOTE" to ("KREDITNOTA" to "KREDITNOTA"),
        "Invoice no." to ("Fakturanr." to "Rokningar nr."),
        "Quote no." to ("Tilbudsnr." to "Tilboð nr."),
        "Proposal no." to ("Forslag nr." to "Uppskot nr."),
        "Credit note no." to ("Kreditnota nr." to "Kreditnota nr."),
        "From" to ("Fra" to "Frá"),
        "Bill to" to ("Faktureres til" to "Rokning til"),
        "Prepared for" to ("Udarbejdet til" to "Gjørt til"),
        "Details" to ("Detaljer" to "Upplýsingar"),
        "Date" to ("Dato" to "Dagfesting"),
        "Due date" to ("Forfaldsdato" to "Gjalddagur"),
        "Valid until" to ("Gyldig til" to "Galdandi til"),
        "Delivery date" to ("Leveringsdato" to "Útflýggjanardagur"),
        "Reference" to ("Reference" to "Tilvísing"),
        "Att.:" to ("Att.:" to "Att.:"),
        "Reg. no.:" to ("Reg.nr.:" to "Skr. nr.:"),
        "DESCRIPTION" to ("BESKRIVELSE" to "LÝSING"),
        "QTY" to ("ANTAL" to "NØGD"),
        "UNIT PRICE" to ("STYKPRIS" to "EINDARPRÍSUR"),
        "AMOUNT" to ("BELØB" to "UPPHÆDD"),
        "Discount" to ("Rabat" to "Avsláttur"),
        "Subtotal" to ("Subtotal" to "Millumsamtal"),
        "Net" to ("Netto" to "Netto"),
        "Total" to ("I alt" to "Íalt"),
        "Total credit" to ("Kredit i alt" to "Kredit íalt"),
        "Paid" to ("Betalt" to "Goldið"),
        "Amount due" to ("At betale" to "At gjalda"),
        "PAID" to ("BETALT" to "GOLDIÐ"),
        "PAYMENT DETAILS" to ("BETALINGSOPLYSNINGER" to "GJALDSUPPLÝSINGAR"),
        "Bank" to ("Bank" to "Banki"),
        "Account" to ("Konto" to "Konta"),
        "Payment reference" to ("Betalingsreference" to "Gjaldstilvísing"),
        "Notes" to ("Bemærkninger" to "Viðmerkingar"),
        "Terms & conditions" to ("Betingelser" to "Treytir"),
        "Accepted by (name & signature)" to ("Accepteret af (navn og underskrift)" to "Góðtikið av (navn og undirskrift)"),
        "Page" to ("Side" to "Síða"),
        "of" to ("af" to "av"),
        "continued" to ("fortsat" to "framhald"),
        "Deposit" to ("Depositum" to "Forgjald"),
        "PURCHASE ORDER" to ("INDKØBSORDRE" to "BÍLEGGING"),
        "SALES RECEIPT" to ("KVITTERING" to "KVITTAN"),
        "Credit amount" to ("Kreditbeløb" to "Kreditupphædd"),
        "Order total" to ("Ordretotal" to "Bílegging íalt"),
        "Amount paid" to ("Betalt beløb" to "Goldin upphædd"),
        "Total paid" to ("Betalt i alt" to "Goldið íalt"),
        "Original invoice" to ("Oprindelig faktura" to "Upprunalig rokning"),
        "Sales receipt no." to ("Kvittering nr." to "Kvittan nr."),
        "Paid with" to ("Betalt med" to "Goldið við"),
        "Card" to ("Kort" to "Kort"),
        "Cash" to ("Kontant" to "Kontant"),
        "Other" to ("Andet" to "Annað"),
        "PAY ONLINE" to ("BETAL ONLINE" to "GJALD Á NETINUM"),
        "Bank transfer" to ("Bankoverførsel" to "Bankflyting"),
        "Purchase order no." to ("Ordrenr." to "Bílegging nr."),
        "Supplier" to ("Leverandør" to "Veitari"),
        "Delivery by" to ("Leveres senest" to "Útflýggjað í seinasta lagi"),
        "in" to ("i" to "í"),
    )

    fun tr(lang: String, s: String): String = when (lang) {
        "da" -> t[s]?.first ?: s
        "fo" -> t[s]?.second ?: s
        else -> s
    }

    fun docLang(c: Company, cu: Customer?): String = cu?.language?.ifBlank { null } ?: c.docLanguage
}
