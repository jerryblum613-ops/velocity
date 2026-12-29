package dev.velocity

// Individual published figures, in Mbps. Use only for the matching download category.
data class Reference(val code:String,val name:String,val slug:String,val fixed:Double,val mobile:Double,
                     val published:String="5 Nov 2025"){
    val source get()="https://datareportal.com/reports/digital-2026-$slug"
}
val references=listOf(
    Reference("IL","Israel","israel",256.99,60.38,"8 Nov 2025"),
    Reference("US","United States","united-states-of-america",285.59,154.48),
    Reference("GB","United Kingdom","united-kingdom",143.83,68.55),
    Reference("CA","Canada","canada",235.44,86.23),
    Reference("IN","India","india",59.07,131.77),
    Reference("AU","Australia","australia",95.29,122.20)
)
fun benchmark(code:String,transport:String,upload:Boolean):Double? {
    if(upload)return null
    val ref=references.find{it.code==code}?:return null
    return when(transport){
        "Cellular"->ref.mobile
        "Wi-Fi","Ethernet"->ref.fixed
        else->null
    }
}
