package com.xorume.emisearchplus.mixin;

import com.xorume.emisearchplus.Config;
import com.xorume.emisearchplus.EmiSearchPlus;
import com.xorume.emisearchplus.parse.ExtPlusParser;
import com.xorume.emisearchplus.query.Queries;
import dev.emi.emi.search.EmiSearch;
import dev.emi.emi.search.Query;
import dev.emi.emi.search.QueryType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Modo "emi": troca as folhas do parser original (prefixos &amp; % ~, acentos, iniciais/fuzzy).
 * Modo "extended_plus": substitui a query inteira pela do parser Extended+.
 */
@Mixin(value = EmiSearch.CompiledQuery.class, remap = false)
public class CompiledQueryMixin {
    @Shadow @Final @Mutable public Query fullQuery;

    // Instance handlers, not static: Forge 1.20.1 ships Mixin 0.8.5, which rejects a static handler in a constructor.
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Ljava/util/regex/Pattern;matcher(Ljava/lang/CharSequence;)Ljava/util/regex/Matcher;"))
    private Matcher esp$tokens(Pattern tokens, CharSequence query) {
        Queries.SKIP_EMI.set(!Queries.ONLY_EMI.get() && (Config.get().extendedPlus() || Queries.ready(query) != null));
        return Queries.EMI_TOKENS.matcher(query);
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/search/QueryType;fromString(Ljava/lang/String;)Ldev/emi/emi/search/QueryType;"))
    private QueryType esp$type(String s) {
        QueryType t = QueryType.fromString(s);
        Queries.EMI_TYPE.set(t);
        return t;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/search/EmiSearch$CompiledQuery;addQuery(Ljava/lang/String;ZLjava/util/List;Ljava/util/function/Function;Ljava/util/function/Function;)V"))
    private void esp$addQuery(String s, boolean negated, List<Query> out, Function<String, Query> normal, Function<String, Query> regex) {
        if (Queries.SKIP_EMI.get()) return;
        Queries.emiAddQuery(s, negated, out, normal, regex, Queries.EMI_TYPE.get() == QueryType.DEFAULT);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void esp$extendedPlus(String query, CallbackInfo ci) {
        Queries.SKIP_EMI.set(false);
        if (Queries.ONLY_EMI.get()) return;
        Queries.Ready ready = Queries.ready(query);
        if (ready != null) {
            Queries.READY.remove();
            this.fullQuery = ready.query();
            return;
        }
        if (!Config.get().extendedPlus()) return;
        try {
            Query q = ExtPlusParser.parseItems(query).query;
            this.fullQuery = q == null ? null : new Queries.Safe(q);
        } catch (Throwable t) {
            EmiSearchPlus.LOG.error("EMI Search Plus: erro ao interpretar '{}'", query, t);
            Queries.ONLY_EMI.set(true);
            try {
                this.fullQuery = new EmiSearch.CompiledQuery(query).fullQuery;
            } finally {
                Queries.ONLY_EMI.set(false);
            }
        }
    }
}
