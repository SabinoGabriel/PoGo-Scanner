package br.local.pogoscan

/** Display requirements without assuming the player has completed a task or received a trade. */
object EvolutionGuide {
    private val trades = setOf("kadabra", "machoke", "graveler", "graveler_alolan", "haunter",
        "boldore", "gurdurr", "karrablast", "shelmet", "phantump")
    private fun trade(s: Species) = s.id in trades || s.id.startsWith("pumpkaboo_")

    private val items = buildMap {
        fun item(name: String, targets: String) = targets.split(" ").forEach { put(it, name) }
        item("Escama de Dragão", "kingdra")
        item("Pedra Solar", "bellossom sunflora whimsicott lilligant")
        item("Pedra do Rei", "politoed slowking")
        item("Revestimento Metálico", "steelix scizor")
        item("Melhoria", "porygon2")
        item("Pedra de Unova", "eelektross chandelure cinccino musharna simisage simisear simipour")
        item("Pedra de Sinnoh", "ambipom dusknoir electivire gliscor gallade lickilicky magmortar mismagius honchkrow porygon_z rhyperior roserade weavile froslass mamoswine tangrowth togekiss yanmega")
    }

    private val walks = mapOf("swoobat" to 1, "sneasler" to 7, "espeon" to 10, "umbreon" to 10,
        "mr_mime" to 15, "sudowoodo" to 15, "chansey" to 15, "milotic" to 20, "pawmot" to 25)
    private val tasks = mapOf(
        "slowking_galarian" to "capture 30 Pokémon do tipo Psíquico",
        "slowbro_galarian" to "capture 30 Pokémon do tipo Veneno",
        "pangoro" to "capture 32 Pokémon do tipo Sombrio",
        "overqwil" to "vença 10 reides", "runerigus" to "vença 10 reides",
        "aromatisse" to "use um Incenso", "slurpuff" to "dê 25 petiscos",
        "sylveon" to "ganhe 70 corações", "florges" to "ganhe 20 corações",
        "sirfetchd" to "faça 10 jogadas excelentes"
    )
    private val time = mapOf(
        "tyrantrum" to "dia", "gumshoos" to "dia", "lurantis" to "dia", "solgaleo" to "dia",
        "lycanroc_midday" to "dia", "espeon" to "dia", "sneasler" to "dia",
        "aurorus" to "noite", "lunala" to "noite", "lycanroc_midnight" to "noite", "umbreon" to "noite",
        "ursaluna" to "noite de lua cheia"
    )
    private val tyrogue = mapOf("hitmonlee" to "Ataque", "hitmonchan" to "Defesa", "hitmontop" to "PS")

    fun paths(s: Species, iv: Ivs?): List<Evolution> {
        val paths = s.evolutions.distinctBy { it.id }
        // PvPoke sometimes lists the same Oinkologne twice, once for each sex.
        if (s.id == "lechonk" && paths.size == 1 && paths.first().id == "oinkologne")
            return paths + paths.first().copy(id = "oinkologne_female")
        if (s.id != "tyrogue" || iv == null) return paths
        val best = maxOf(iv.atk, iv.def, iv.sta)
        return paths.filter { when (it.id) {
            "hitmonlee" -> iv.atk == best
            "hitmonchan" -> iv.def == best
            "hitmontop" -> iv.sta == best
            else -> true
        } }
    }

    private fun condition(s: Species, target: String): String = buildList {
        items[target]?.let { add(it) }
        walks[target]?.let { add("caminhe $it km com ${s.name} como companheiro") }
        tasks[target]?.let { add("com ${s.name} como companheiro, $it") }
        time[target]?.let { add(it) }
        when (target) {
            "espeon", "umbreon" -> add("ganhe 2 doces na caminhada e mantenha Eevee como companheiro ao evoluir")
            "leafeon" -> add("perto de um Módulo Atrair Musgoso")
            "glaceon", "crabominable" -> add("perto de um Módulo Atrair Glacial")
            "magnezone", "probopass", "vikavolt" -> add("perto de um Módulo Atrair Magnético")
            "goodra" -> if (s.id == "sliggoo") add("chuva no jogo ou Módulo Atrair Chuvoso")
            "gallade", "mothim", "oinkologne" -> add("macho")
            "froslass", "vespiquen", "salazzle", "oinkologne_female" -> add("fêmea")
            "malamar" -> add("vire o celular de cabeça para baixo")
            "vaporeon", "jolteon", "flareon" -> add("resultado aleatório pelo botão com ?")
            "cascoon", "silcoon" -> add("resultado aleatório")
            "kleavor" -> add("confira se a evolução está liberada no jogo")
        }
        if (target.startsWith("wormadam")) add("fêmea, mantém a capa")
        if (s.id == "tyrogue") tyrogue[target]?.let { add("maior IV em $it") }
    }.joinToString(" · ")

    fun describe(dex: Dex, s: Species, iv: Ivs? = null, shadow: Boolean = false, level: Double? = null): String {
        val options = paths(s, iv)
        val rows = options.mapNotNull { ev ->
            val target = dex.byId[ev.id] ?: return@mapNotNull null
            val cost = if (ev.candy > 0) "${ev.candy} doces" else "custo a confirmar"
            val free = if (trade(s) && !shadow) " ou 0 doces se recebido em troca" else ""
            val requirement = condition(s, ev.id)
            buildString {
                append("${target.label} · $cost$free")
                if (requirement.isNotEmpty()) append("\n$requirement")
                if (iv != null && level != null) {
                    val cpm = dex.row(level).cpm
                    append("\nPC ${dex.cp(target, iv, cpm)} · PS ${dex.hp(target, iv, cpm)} com os IVs atuais")
                }
            }
        }
        val note = when {
            trade(s) && shadow -> "Sombrosos não podem ser trocados."
            trade(s) -> "A troca muda o dono. Os IVs mudam e cada exemplar só pode ser trocado uma vez. O desconto vale também se recebido em uma fase anterior."
            s.id == "tyrogue" && options.size > 1 -> "Em caso de empate no maior IV, o resultado é aleatório entre as opções empatadas."
            s.id == "eevee" -> "Confira a silhueta antes de gastar os doces. Os atalhos por apelido funcionam uma vez por evolução."
            s.id == "rockruff" -> "Somente Rockruff compatível com a forma Crepúsculo pode evoluir para ela ao entardecer. Confira a silhueta."
            s.id == "zygarde_10" -> "Mudança de forma para 50% · 50 células de Zygarde coletadas em Rotas."
            s.id == "zygarde" -> "Mudança para a Forma Completa · 200 células de Zygarde coletadas em Rotas."
            s.id == "rayquaza" -> "Mega Rayquaza · 400 de Megaenergia na primeira vez. Ensine Ascensão do Dragão com um Meteorito."
            s.id == "farfetchd" -> "Só a forma de Galar evolui para Sirfetch’d."
            s.id == "qwilfish" -> "Só a forma de Hisui evolui para Overqwil."
            s.id == "linoone" -> "Só a forma de Galar evolui para Obstagoon."
            else -> ""
        }
        return (rows + note).filter { it.isNotEmpty() }.joinToString("\n\n")
    }
}
