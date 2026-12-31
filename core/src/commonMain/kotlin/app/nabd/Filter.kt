package app.nabd

/** The feed choices that decide which stories show. The apps hold them in Compose state ([FeedState]); anything else can use [Filter]. */
interface StoryFilter {
    val topic: String?; val sort: String; val lang: String; val unread: Boolean; val source: String?; val query: String
    /** Stories stay put after being read until the filters change or new ones arrive */
    val keep: Set<String>
}
data class Filter(
    override val topic: String? = null, override val sort: String = "top", override val lang: String = "all", override val unread: Boolean = false,
    override val source: String? = null, override val query: String = "", override val keep: Set<String> = emptySet(),
) : StoryFilter

fun filterStories(st: State, f: StoryFilter, now: Long): List<Story> {
    val s = st.settings; val on = st.sources.filter { it.enabled }.map { it.id }.toSet(); val q = f.query.trim()
    val list = st.articles.filter { a -> (a.sourceId in on) && (f.lang == "all" || a.lang == f.lang) && (f.source == null || a.sourceId == f.source) &&
        (q.isEmpty() || a.title.contains(q, true) || a.excerpt.contains(q, true) || a.sourceName.contains(q, true) || (st.cards["${a.id}:${s.lang}"]?.title?.contains(q, true) == true)) && s.muted.none { matchesKeyword(a, it) } }
    val out = stories(list, now, s, if (st.personal && f.sort != "covered") st.ratings else emptyMap()).filter { x -> (f.topic == null || x.all.any { f.topic in it.topics }) && (!f.unread || x.all.none { it.read } || x.lead.id in f.keep) }
    return if (f.sort == "new") out.sortedByDescending { it.all.first().published } else out.sortedByDescending { it.score }
}

fun textFor(s: State, a: Article, lang: String): CardText = (if (a.lang != lang && s.settings.autoTranslate) s.cards["${a.id}:$lang"] else null) ?: CardText(a.title, a.excerpt)
