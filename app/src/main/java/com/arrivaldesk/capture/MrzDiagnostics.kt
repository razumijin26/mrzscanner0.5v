package com.arrivaldesk.capture

/** Fixed diagnostic categories. Raw OCR text is never exported. */
data class MrzAttempt(val result:Mrz.Result?,val reason:String)
object MrzDiagnostics{
    fun text(raw:String,hint:String):MrzAttempt{
        val normalized=Mrz.normalize(raw.take(16000))
        if(normalized.isBlank())return MrzAttempt(null,"no_text")
        val results=Mrz.candidates(normalized,hint)
        if(results.size==1)return MrzAttempt(results.single(),"found")
        if(results.size>1)return MrzAttempt(null,"multiple_valid")
        val patterns=if(hint=="Auto")listOf(listOf(44,44),listOf(36,36),listOf(30,30,30))else when(hint){
            "TD3"->listOf(listOf(44,44));"TD2"->listOf(listOf(36,36));"TD1"->listOf(listOf(30,30,30));else->emptyList()
        }
        val lengths=normalized.lines().map{it.length}
        val plausible=patterns.any{p->lengths.windowed(p.size).any{it==p}}
        return MrzAttempt(null,if(plausible)"validation_failed" else "line_length_mismatch")
    }
    fun grid(raw:String,hint:String,penalty:Double):MrzAttempt{
        if(raw.isBlank())return MrzAttempt(null,"no_text")
        val parsed=Mrz.parse(raw)
        if(!parsed.valid)return MrzAttempt(null,text(raw,hint).reason.let{if(it=="found")"validation_failed" else it})
        if(hint!="Auto"&&parsed.format!=hint)return MrzAttempt(null,"format_mismatch")
        if(!penalty.isFinite()||penalty>=.29)return MrzAttempt(null,"grid_penalty")
        return MrzAttempt(parsed,"found")
    }
}
