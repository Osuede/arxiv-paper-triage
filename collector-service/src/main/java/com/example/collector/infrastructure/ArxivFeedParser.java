package com.example.collector.infrastructure;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import com.example.collector.domain.Paper;
import com.example.collector.domain.UpstreamUnavailableException;

/**
 * Part of the arXiv adapter: reads arXiv's Atom feed into papers. It knows nothing about HTTP,
 * so it is tested on the saved arXiv answer directly.
 *
 * <p>Each paper gets the arXiv id without its version as {@code paperId}, the Atom {@code <id>}
 * URL as {@code link}, and the requested category (spec section 5). A feed that cannot be read
 * becomes an UpstreamUnavailableException.
 */
public class ArxivFeedParser {

    private static final String ATOM = "http://www.w3.org/2005/Atom";
    private static final String ABSTRACT_PATH = "/abs/";
    private static final Pattern VERSION_SUFFIX = Pattern.compile("v\\d+$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /** The papers of the feed, in feed order, each with the given category. */
    public List<Paper> parse(byte[] atom, String category) {
        Document feed;
        try {
            feed = secureParser().parse(new ByteArrayInputStream(atom));
        } catch (SAXException | IOException e) {
            throw new UpstreamUnavailableException("arXiv sent an answer that cannot be read", e);
        }
        List<Paper> papers = new ArrayList<>();
        for (Element entry : children(feed.getDocumentElement(), "entry")) {
            papers.add(toPaper(entry, category));
        }
        return papers;
    }

    private static Paper toPaper(Element entry, String category) {
        String id = text(entry, "id");
        if (id == null) {
            throw new UpstreamUnavailableException("arXiv sent an entry without an id");
        }
        if (id.contains("/api/errors")) {
            throw new UpstreamUnavailableException("arXiv reported an error: " + collapse(text(entry, "summary")));
        }
        int abstractPath = id.indexOf(ABSTRACT_PATH);
        if (abstractPath < 0) {
            throw new UpstreamUnavailableException("arXiv sent an id that is not an abstract URL: " + id);
        }
        String paperId = VERSION_SUFFIX.matcher(id.substring(abstractPath + ABSTRACT_PATH.length())).replaceFirst("");
        try {
            return new Paper(paperId, collapse(text(entry, "title")), collapse(text(entry, "summary")),
                    authors(entry), category, Instant.parse(text(entry, "published")), id);
        } catch (RuntimeException e) {
            throw new UpstreamUnavailableException("arXiv sent an entry that cannot be read: " + id, e);
        }
    }

    private static List<String> authors(Element entry) {
        List<String> names = new ArrayList<>();
        for (Element author : children(entry, "author")) {
            String name = collapse(text(author, "name"));
            if (name != null && !name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    /** The direct Atom child elements with this name. */
    private static List<Element> children(Element parent, String name) {
        List<Element> found = new ArrayList<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && ATOM.equals(element.getNamespaceURI())
                    && name.equals(element.getLocalName())) {
                found.add(element);
            }
        }
        return found;
    }

    private static String text(Element parent, String name) {
        List<Element> found = children(parent, name);
        return found.isEmpty() ? null : found.get(0).getTextContent();
    }

    /** Trims and turns every run of spaces and line breaks into one space; Atom wraps long text. */
    private static String collapse(String text) {
        return text == null ? null : WHITESPACE.matcher(text).replaceAll(" ").strip();
    }

    /** A namespace-aware parser that refuses DOCTYPEs, so the feed cannot pull in external entities. */
    private static DocumentBuilder secureParser() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder parser = factory.newDocumentBuilder();
            parser.setErrorHandler(new DefaultHandler()); // report errors as exceptions, not on stderr
            return parser;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("The XML parser cannot be configured securely", e);
        }
    }
}
