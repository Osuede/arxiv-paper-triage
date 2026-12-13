package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.collector.domain.Paper;
import com.example.collector.domain.UpstreamUnavailableException;

/** Parses the saved real arXiv answer and small hand-written feeds; no HTTP is involved. */
class ArxivFeedParserTest {

    private final ArxivFeedParser parser = new ArxivFeedParser();

    @Test
    void parsesTheSavedRealArxivAnswer() throws IOException {
        List<Paper> papers = parser.parse(savedArxivAnswer(), "cs.LG");

        assertThat(papers).extracting(Paper::paperId)
                .containsExactly("2612.17344", "2612.17340", "2612.17321", "2612.17319", "2612.17314");
        Paper first = papers.get(0);
        assertThat(first.title()).isEqualTo("SoPhy: Physically Plausible Video Generation via Self-Distillation");
        assertThat(first.summary()).startsWith("Video diffusion models can synthesize visually realistic scenes")
                .endsWith("representation alignment baselines using large pretrained models.");
        assertThat(first.authors())
                .containsExactly("Md Haider Zama", "David Romero", "Salman Khan", "Ivan Laptev", "Fabio Pizzati");
        assertThat(first.publishedAt()).isEqualTo(Instant.parse("2026-12-10T18:59:55Z"));
        assertThat(first.link()).isEqualTo("http://arxiv.org/abs/2612.17344v1");
        // Its primary category is cs.CV, but the paper keeps the category that was fetched (spec section 5).
        assertThat(papers).extracting(Paper::category).containsOnly("cs.LG");
        assertThat(papers).allSatisfy(paper -> {
            assertThat(paper.link()).isEqualTo("http://arxiv.org/abs/" + paper.paperId() + "v1");
            assertThat(paper.authors()).isNotEmpty();
        });
    }

    @Test
    void anEmptyFeedGivesNoPapers() {
        assertThat(parser.parse(feed(), "cs.LG")).isEmpty();
    }

    @Test
    void dropsTheVersionFromTheIdButKeepsItInTheLink() {
        byte[] atom = feed(entry("http://arxiv.org/abs/2612.01234v12", "Title", "Abstract", "2026-12-10T18:00:00Z"));

        Paper paper = parser.parse(atom, "cs.LG").get(0);

        assertThat(paper.paperId()).isEqualTo("2612.01234");
        assertThat(paper.link()).isEqualTo("http://arxiv.org/abs/2612.01234v12");
    }

    @Test
    void turnsLineBreaksInTitleAbstractAndNamesIntoSingleSpaces() {
        byte[] atom = feed("""
                <entry>
                  <id>http://arxiv.org/abs/2612.01234v1</id>
                  <title>A title that
                    wraps</title>
                  <summary>  This paper has been
                    withdrawn by the author.
                  </summary>
                  <published>2026-12-10T18:00:00Z</published>
                  <author><name>  A.
                    Researcher </name></author>
                </entry>
                """);

        Paper paper = parser.parse(atom, "cs.LG").get(0);

        assertThat(paper.title()).isEqualTo("A title that wraps");
        assertThat(paper.summary()).isEqualTo("This paper has been withdrawn by the author.");
        assertThat(paper.authors()).containsExactly("A. Researcher");
    }

    @Test
    void aMissingAbstractIsLeftForTheFilters() {
        byte[] atom = feed("""
                <entry>
                  <id>http://arxiv.org/abs/2612.01234v1</id>
                  <title>No abstract</title>
                  <published>2026-12-10T18:00:00Z</published>
                </entry>
                """);

        Paper paper = parser.parse(atom, "cs.LG").get(0);

        assertThat(paper.summary()).isNull();
        assertThat(paper.authors()).isEmpty();
    }

    @Test
    void anAnswerThatIsNotXmlIsUpstreamUnavailable() {
        byte[] html = "<html>Service temporarily unavailable".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> parser.parse(html, "cs.LG"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv sent an answer that cannot be read");
    }

    @Test
    void anArxivErrorEntryIsUpstreamUnavailable() {
        byte[] atom = feed("""
                <entry>
                  <id>http://arxiv.org/api/errors#incorrect_id_format_for_1234</id>
                  <title>Error</title>
                  <summary>incorrect id format for 1234</summary>
                </entry>
                """);

        assertThatThrownBy(() -> parser.parse(atom, "cs.LG"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv reported an error: incorrect id format for 1234");
    }

    @Test
    void anEntryWithoutAnIdIsUpstreamUnavailable() {
        byte[] atom = feed("""
                <entry>
                  <title>No id</title>
                  <summary>Abstract</summary>
                  <published>2026-12-10T18:00:00Z</published>
                </entry>
                """);

        assertThatThrownBy(() -> parser.parse(atom, "cs.LG"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv sent an entry without an id");
    }

    @Test
    void anEntryWithABadDateIsUpstreamUnavailable() {
        byte[] atom = feed(entry("http://arxiv.org/abs/2612.01234v1", "Title", "Abstract", "yesterday"));

        assertThatThrownBy(() -> parser.parse(atom, "cs.LG"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessageContaining("2612.01234v1");
    }

    @Test
    void anEntryWhoseIdIsNotAnAbstractUrlIsUpstreamUnavailable() {
        byte[] atom = feed(entry("urn:something-else", "Title", "Abstract", "2026-12-10T18:00:00Z"));

        assertThatThrownBy(() -> parser.parse(atom, "cs.LG"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessageContaining("urn:something-else");
    }

    @Test
    void refusesAFeedWithADoctypeSoNoExternalEntityIsRead() {
        byte[] atom = """
                <?xml version="1.0"?>
                <!DOCTYPE feed [<!ENTITY secret SYSTEM "file:///etc/passwd">]>
                <feed xmlns="http://www.w3.org/2005/Atom"><title>&secret;</title></feed>
                """.getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> parser.parse(atom, "cs.LG"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasMessage("arXiv sent an answer that cannot be read");
    }

    /** An Atom feed with these entries. Also used by ArxivPaperSourceTest. */
    static byte[] feed(String... entries) {
        return ("""
                <?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns="http://www.w3.org/2005/Atom">
                %s
                </feed>
                """.formatted(String.join("\n", entries))).getBytes(StandardCharsets.UTF_8);
    }

    static String entry(String id, String title, String summary, String published) {
        return """
                <entry>
                  <id>%s</id>
                  <title>%s</title>
                  <summary>%s</summary>
                  <published>%s</published>
                  <author><name>A. Researcher</name></author>
                </entry>
                """.formatted(id, title, summary, published);
    }

    /** The real arXiv answer saved as a fixture (5 newest cs.LG papers). Also used by ArxivPaperSourceTest. */
    static byte[] savedArxivAnswer() throws IOException {
        try (InputStream in = ArxivFeedParserTest.class.getResourceAsStream("/arxiv/cs-LG-newest.atom.xml")) {
            assertThat(in).as("saved arXiv answer").isNotNull();
            return in.readAllBytes();
        }
    }
}
