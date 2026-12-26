package com.memberrecord.service;

import com.memberrecord.domain.CareMeasure;
import com.memberrecord.dto.IngestStatusResponse;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;

/** One small server-rendered page, so there is no front end to build or host. */
public final class IngestStatusPage {

    private static final String STYLE = """
            body{font:16px/1.5 system-ui,sans-serif;color:#1c2430;background:#f6f7f9;margin:0;padding:32px}
            main{max-width:1080px;margin:auto}h1{font-size:24px;margin:0}h2{font-size:16px;margin:0 0 8px}
            .sub{color:#56606e;margin:4px 0 24px}
            .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(240px,1fr));gap:16px;margin-bottom:16px}
            section{background:#fff;border:1px solid #dde1e7;border-radius:8px;padding:16px;overflow-x:auto}
            table{border-collapse:collapse;width:100%;font-size:14px}
            th,td{text-align:left;padding:6px 12px 6px 0;border-top:1px solid #eceff3;white-space:nowrap}
            th{color:#56606e;font-weight:500;border-top:0}.n{text-align:right;font-variant-numeric:tabular-nums}
            .bad{color:#a3261c;font-weight:600}.warn{color:#8a5300;font-weight:600}.ok{color:#1c6b3c;font-weight:600}
            """;

    private IngestStatusPage() {
    }

    public static String render(IngestStatusResponse s) {
        StringBuilder html = new StringBuilder(4096);
        html.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>Ingest status</title><style>").append(STYLE).append("</style></head><body><main>")
                .append("<h1>Ingest status</h1><p class=\"sub\">Tenant ").append(text(s.tenant()))
                .append(" · worklist date ").append(text(s.worklistDate())).append(" · last run ")
                .append(s.lastRun() == null ? "none yet" : time(s.lastRun().startedAt())).append("</p>")
                .append("<div class=\"grid\">");
        counts(html, "Totals", s.totals());
        counts(html, "Worklist", s.worklist());
        counts(html, "Open gaps", s.openGaps());
        counts(html, "Data issues", s.dataIssues());
        counts(html, "Rejected records waiting", s.openDeadLetters());
        html.append("</div>");
        runs(html, s);
        return html.append("</main></body></html>").toString();
    }

    private static void counts(StringBuilder html, String title, Map<String, Long> counts) {
        html.append("<section><h2>").append(title).append("</h2><table>");
        if (counts.isEmpty()) {
            html.append("<tr><td>None</td></tr>");
        }
        counts.forEach((name, value) -> html.append("<tr><td>").append(text(label(name)))
                .append("</td><td class=\"n\">").append(value).append("</td></tr>"));
        html.append("</table></section>");
    }

    private static void runs(StringBuilder html, IngestStatusResponse s) {
        html.append("<section><h2>Recent runs</h2><table><tr><th>Started (UTC)</th><th>FeedType</th><th>Status</th>")
                .append("<th class=\"n\">Received</th><th class=\"n\">New</th><th class=\"n\">Duplicates</th>")
                .append("<th class=\"n\">Rejected</th><th class=\"n\">Members changed</th></tr>");
        for (IngestStatusResponse.Run r : s.recentRuns()) {
            html.append("<tr><td>").append(time(r.startedAt())).append("</td><td>").append(text(r.feed()))
                    .append("</td><td class=\"").append(style(r.status())).append("\">")
                    .append(text(label(r.status()))).append("</td>");
            for (int value : new int[] {r.received(), r.newEvents(), r.duplicates(), r.rejected(),
                    r.membersChanged()}) {
                html.append("<td class=\"n\">").append(value).append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</table></section>");
    }

    private static String style(String status) {
        return switch (status) {
            case "COMPLETED" -> "ok";
            case "FAILED", "REJECTED" -> "bad";
            default -> "warn";
        };
    }

    private static String label(String name) {
        return CareMeasure.fromCode(name).isPresent() ? name : name.replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    private static String time(Instant value) {
        return text(value.truncatedTo(ChronoUnit.SECONDS));
    }

    private static String text(Object value) {
        return HtmlUtils.htmlEscape(String.valueOf(value));
    }
}
