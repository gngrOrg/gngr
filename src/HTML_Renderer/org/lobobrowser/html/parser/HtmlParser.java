/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: lobochief@users.sourceforge.net
 */
/*
 * Created on Aug 28, 2005
 */
package org.lobobrowser.html.parser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.LineNumberReader;
import java.io.Reader;
import java.io.UnsupportedEncodingException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.lobobrowser.html.domimpl.DocumentTypeImpl;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.io.WritableLineReader;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;

/**
 * The <code>HtmlParser</code> class is an HTML DOM parser. This parser provides
 * the functionality for the standard DOM parser implementation
 * {@link org.lobobrowser.html.parser.DocumentBuilderImpl}. This parser class
 * may be used directly when a different DOM implementation is preferred.
 */
public class HtmlParser {
  private static final Logger logger = Logger.getLogger(HtmlParser.class.getName());
  private final Document document;
  private final UserAgentContext ucontext;
  private final ErrorHandler errorHandler;
  private final boolean isXML;

  // TODO: The quirks mode should go
  private static final boolean QUIRKS_MODE = true;
  private static final String CDATA_START = "[CDATA[";
  private static final int NO_PENDING_CHAR = -2;
  private Node lastRootElement = null;
  private Node lastHeadElement = null;
  private Node lastBodyElement = null;
  private boolean needRoot;

  private static final Map<String, Character> ENTITIES = Map.ofEntries(
      Map.entry("amp", '&'),
      Map.entry("lt", '<'),
      Map.entry("gt", '>'),
      Map.entry("quot", '"'),
      Map.entry("nbsp", (char) 160),

      Map.entry("lsquo", '\u2018'),
      Map.entry("rsquo", '\u2019'),

      Map.entry("frasl", (char) 47),
      Map.entry("ndash", (char) 8211),
      Map.entry("mdash", (char) 8212),
      Map.entry("iexcl", (char) 161),
      Map.entry("cent", (char) 162),
      Map.entry("pound", (char) 163),
      Map.entry("curren", (char) 164),
      Map.entry("yen", (char) 165),
      Map.entry("brvbar", (char) 166),
      Map.entry("brkbar", (char) 166),
      Map.entry("sect", (char) 167),
      Map.entry("uml", (char) 168),
      Map.entry("die", (char) 168),
      Map.entry("copy", (char) 169),
      Map.entry("ordf", (char) 170),
      Map.entry("laquo", (char) 171),
      Map.entry("not", (char) 172),
      Map.entry("shy", (char) 173),
      Map.entry("reg", (char) 174),
      Map.entry("macr", (char) 175),
      Map.entry("hibar", (char) 175),
      Map.entry("deg", (char) 176),
      Map.entry("plusmn", (char) 177),
      Map.entry("sup2", (char) 178),
      Map.entry("sup3", (char) 179),
      Map.entry("acute", (char) 180),
      Map.entry("micro", (char) 181),
      Map.entry("para", (char) 182),
      Map.entry("middot", (char) 183),
      Map.entry("cedil", (char) 184),
      Map.entry("sup1", (char) 185),
      Map.entry("ordm", (char) 186),
      Map.entry("raquo", (char) 187),
      Map.entry("frac14", (char) 188),
      Map.entry("frac12", (char) 189),
      Map.entry("frac34", (char) 190),
      Map.entry("iquest", (char) 191),
      Map.entry("Agrave", (char) 192),
      Map.entry("Aacute", (char) 193),
      Map.entry("Acirc", (char) 194),
      Map.entry("Atilde", (char) 195),
      Map.entry("Auml", (char) 196),
      Map.entry("Aring", (char) 197),
      Map.entry("AElig", (char) 198),
      Map.entry("Ccedil", (char) 199),
      Map.entry("Egrave", (char) 200),
      Map.entry("Eacute", (char) 201),
      Map.entry("Ecirc", (char) 202),
      Map.entry("Euml", (char) 203),
      Map.entry("Igrave", (char) 204),
      Map.entry("Iacute", (char) 205),
      Map.entry("Icirc", (char) 206),
      Map.entry("Iuml", (char) 207),
      Map.entry("ETH", (char) 208),
      Map.entry("Ntilde", (char) 209),
      Map.entry("Ograve", (char) 210),
      Map.entry("Oacute", (char) 211),
      Map.entry("Ocirc", (char) 212),
      Map.entry("Otilde", (char) 213),
      Map.entry("Ouml", (char) 214),
      Map.entry("times", (char) 215),
      Map.entry("Oslash", (char) 216),
      Map.entry("Ugrave", (char) 217),
      Map.entry("Uacute", (char) 218),
      Map.entry("Ucirc", (char) 219),
      Map.entry("Uuml", (char) 220),
      Map.entry("Yacute", (char) 221),
      Map.entry("THORN", (char) 222),
      Map.entry("szlig", (char) 223),
      Map.entry("agrave", (char) 224),
      Map.entry("aacute", (char) 225),
      Map.entry("acirc", (char) 226),
      Map.entry("atilde", (char) 227),
      Map.entry("auml", (char) 228),
      Map.entry("aring", (char) 229),
      Map.entry("aelig", (char) 230),
      Map.entry("ccedil", (char) 231),
      Map.entry("egrave", (char) 232),
      Map.entry("eacute", (char) 233),
      Map.entry("ecirc", (char) 234),
      Map.entry("euml", (char) 235),
      Map.entry("igrave", (char) 236),
      Map.entry("iacute", (char) 237),
      Map.entry("icirc", (char) 238),
      Map.entry("iuml", (char) 239),
      Map.entry("eth", (char) 240),
      Map.entry("ntilde", (char) 241),
      Map.entry("ograve", (char) 242),
      Map.entry("oacute", (char) 243),
      Map.entry("ocirc", (char) 244),
      Map.entry("otilde", (char) 245),
      Map.entry("ouml", (char) 246),
      Map.entry("divide", (char) 247),
      Map.entry("oslash", (char) 248),
      Map.entry("ugrave", (char) 249),
      Map.entry("uacute", (char) 250),
      Map.entry("ucirc", (char) 251),
      Map.entry("uuml", (char) 252),
      Map.entry("yacute", (char) 253),
      Map.entry("thorn", (char) 254),
      Map.entry("yuml", (char) 255),

      // symbols from http://de.selfhtml.org/html/referenz/zeichen.htm

      // greek letters
      Map.entry("Alpha", (char) 913),
      Map.entry("Beta", (char) 914),
      Map.entry("Gamma", (char) 915),
      Map.entry("Delta", (char) 916),
      Map.entry("Epsilon", (char) 917),
      Map.entry("Zeta", (char) 918),
      Map.entry("Eta", (char) 919),
      Map.entry("Theta", (char) 920),
      Map.entry("Iota", (char) 921),
      Map.entry("Kappa", (char) 922),
      Map.entry("Lambda", (char) 923),
      Map.entry("Mu", (char) 924),
      Map.entry("Nu", (char) 925),
      Map.entry("Xi", (char) 926),
      Map.entry("Omicron", (char) 927),
      Map.entry("Pi", (char) 928),
      Map.entry("Rho", (char) 929),
      Map.entry("Sigma", (char) 930),
      Map.entry("Sigmaf", (char) 931),
      Map.entry("Tau", (char) 932),
      Map.entry("Upsilon", (char) 933),
      Map.entry("Phi", (char) 934),
      Map.entry("Chi", (char) 935),
      Map.entry("Psi", (char) 936),
      Map.entry("Omega", (char) 937),

      Map.entry("alpha", (char) 945),
      Map.entry("beta", (char) 946),
      Map.entry("gamma", (char) 947),
      Map.entry("delta", (char) 948),
      Map.entry("epsilon", (char) 949),
      Map.entry("zeta", (char) 950),
      Map.entry("eta", (char) 951),
      Map.entry("theta", (char) 952),
      Map.entry("iota", (char) 953),
      Map.entry("kappa", (char) 954),
      Map.entry("lambda", (char) 955),
      Map.entry("mu", (char) 956),
      Map.entry("nu", (char) 957),
      Map.entry("xi", (char) 958),
      Map.entry("omicron", (char) 959),
      Map.entry("pi", (char) 960),
      Map.entry("rho", (char) 961),
      Map.entry("sigma", (char) 962),
      Map.entry("sigmaf", (char) 963),
      Map.entry("tau", (char) 964),
      Map.entry("upsilon", (char) 965),
      Map.entry("phi", (char) 966),
      Map.entry("chi", (char) 967),
      Map.entry("psi", (char) 968),
      Map.entry("omega", (char) 969),
      Map.entry("thetasym", (char) 977),
      Map.entry("upsih", (char) 978),
      Map.entry("piv", (char) 982),

      // math symbols
      Map.entry("forall", (char) 8704),
      Map.entry("part", (char) 8706),
      Map.entry("exist", (char) 8707),
      Map.entry("empty", (char) 8709),
      Map.entry("nabla", (char) 8711),
      Map.entry("isin", (char) 8712),
      Map.entry("notin", (char) 8713),
      Map.entry("ni", (char) 8715),
      Map.entry("prod", (char) 8719),
      Map.entry("sum", (char) 8721),
      Map.entry("minus", (char) 8722),
      Map.entry("lowast", (char) 8727),
      Map.entry("radic", (char) 8730),
      Map.entry("prop", (char) 8733),
      Map.entry("infin", (char) 8734),
      Map.entry("ang", (char) 8736),
      Map.entry("and", (char) 8743),
      Map.entry("or", (char) 8744),
      Map.entry("cap", (char) 8745),
      Map.entry("cup", (char) 8746),
      Map.entry("int", (char) 8747),
      Map.entry("there4", (char) 8756),
      Map.entry("sim", (char) 8764),
      Map.entry("cong", (char) 8773),
      Map.entry("asymp", (char) 8776),
      Map.entry("ne", (char) 8800),
      Map.entry("equiv", (char) 8801),
      Map.entry("le", (char) 8804),
      Map.entry("ge", (char) 8805),
      Map.entry("sub", (char) 8834),
      Map.entry("sup", (char) 8835),
      Map.entry("nsub", (char) 8836),
      Map.entry("sube", (char) 8838),
      Map.entry("supe", (char) 8839),
      Map.entry("oplus", (char) 8853),
      Map.entry("otimes", (char) 8855),
      Map.entry("perp", (char) 8869),
      Map.entry("sdot", (char) 8901),
      Map.entry("loz", (char) 9674),

      // technical symbols
      Map.entry("lceil", (char) 8968),
      Map.entry("rceil", (char) 8969),
      Map.entry("lfloor", (char) 8970),
      Map.entry("rfloor", (char) 8971),
      Map.entry("lang", (char) 9001),
      Map.entry("rang", (char) 9002),

      // arrow symbols
      Map.entry("larr", (char) 8592),
      Map.entry("uarr", (char) 8593),
      Map.entry("rarr", (char) 8594),
      Map.entry("darr", (char) 8595),
      Map.entry("harr", (char) 8596),
      Map.entry("crarr", (char) 8629),
      Map.entry("lArr", (char) 8656),
      Map.entry("uArr", (char) 8657),
      Map.entry("rArr", (char) 8658),
      Map.entry("dArr", (char) 8659),
      Map.entry("hArr", (char) 8960),

      // divers symbols
      Map.entry("bull", (char) 8226),
      Map.entry("prime", (char) 8242),
      Map.entry("Prime", (char) 8243),
      Map.entry("oline", (char) 8254),
      Map.entry("weierp", (char) 8472),
      Map.entry("image", (char) 8465),
      Map.entry("real", (char) 8476),
      Map.entry("trade", (char) 8482),
      Map.entry("euro", (char) 8364),
      Map.entry("alefsym", (char) 8501),
      Map.entry("spades", (char) 9824),
      Map.entry("clubs", (char) 9827),
      Map.entry("hearts", (char) 9829),
      Map.entry("diams", (char) 9830),

      // ext lat symbols
      Map.entry("OElig", (char) 338),
      Map.entry("oelig", (char) 339),
      Map.entry("Scaron", (char) 352),
      Map.entry("scaron", (char) 353),
      Map.entry("fnof", (char) 402),

      // interpunction
      Map.entry("ensp", (char) 8194),
      Map.entry("emsp", (char) 8195),
      Map.entry("thinsp", (char) 8201),
      Map.entry("zwnj", (char) 8204),
      Map.entry("zwj", (char) 8205),
      Map.entry("lrm", (char) 8206),
      Map.entry("rlm", (char) 8207),

      Map.entry("sbquo", (char) 8218),
      Map.entry("ldquo", (char) 8220),
      Map.entry("rdquo", (char) 8221),
      Map.entry("bdquo", (char) 8222),
      Map.entry("dagger", (char) 8224),
      Map.entry("Dagger", (char) 8225),
      Map.entry("hellip", (char) 8230),
      Map.entry("permil", (char) 8240),
      Map.entry("lsaquo", (char) 8249),
      Map.entry("rsaquo", (char) 8250),

      // diacrit symb
      Map.entry("circ", (char) 710),
      Map.entry("tilde", (char) 732));

  private static final Map<String, ElementInfo> ELEMENT_INFOS;

  /**
   * A node <code>UserData</code> key used to tell nodes that their content may
   * be about to be modified. Elements could use this to temporarily suspend
   * notifications. The value set will be either <code>Boolean.TRUE</code> or
   * <code>Boolean.FALSE</code>.
   */
  public static final String MODIFYING_KEY = "cobra.suspend";

  static {
    final ElementInfo optionalEndElement = new ElementInfo(true, ElementInfo.END_ELEMENT_OPTIONAL);
    final ElementInfo forbiddenEndElement = new ElementInfo(false, ElementInfo.END_ELEMENT_FORBIDDEN);
    final ElementInfo onlyTextDE = new ElementInfo(false, ElementInfo.END_ELEMENT_REQUIRED, true);
    final ElementInfo onlyText = new ElementInfo(false, ElementInfo.END_ELEMENT_REQUIRED, false);

    final Set<String> tableCellStopElements = Set.of("TH", "TD", "TR");
    final ElementInfo tableCellElement = new ElementInfo(true, ElementInfo.END_ELEMENT_OPTIONAL, tableCellStopElements);

    final Set<String> headStopElements = Set.of("BODY", "DIV", "SPAN", "TABLE");
    final ElementInfo headElement = new ElementInfo(true, ElementInfo.END_ELEMENT_OPTIONAL, headStopElements);

    final Set<String> optionStopElements = Set.of("OPTION", "SELECT");
    final ElementInfo optionElement = new ElementInfo(true, ElementInfo.END_ELEMENT_OPTIONAL, optionStopElements);

    final Set<String> paragraphStopElements = Set.of("P", "DIV", "TABLE", "PRE", "UL", "OL");
    final ElementInfo paragraphElement = new ElementInfo(true, ElementInfo.END_ELEMENT_OPTIONAL, paragraphStopElements);

    // Set liStopElements = new HashSet();
    // liStopElements.add("LI");
    // liStopElements.add("UL");
    // liStopElements.add("OL");

    ELEMENT_INFOS = Map.ofEntries(
        Map.entry("NOSCRIPT", new ElementInfo(true, ElementInfo.END_ELEMENT_REQUIRED, null, true)),

        Map.entry("SCRIPT", onlyText),
        Map.entry("STYLE", onlyText),
        Map.entry("TEXTAREA", onlyTextDE),
        Map.entry("IMG", forbiddenEndElement),
        Map.entry("META", forbiddenEndElement),
        Map.entry("LINK", forbiddenEndElement),
        Map.entry("BASE", forbiddenEndElement),
        Map.entry("INPUT", forbiddenEndElement),
        Map.entry("FRAME", forbiddenEndElement),
        Map.entry("BR", forbiddenEndElement),
        Map.entry("HR", forbiddenEndElement),
        Map.entry("EMBED", forbiddenEndElement),
        Map.entry("SPACER", forbiddenEndElement),

        Map.entry("P", paragraphElement),
        Map.entry("LI", optionalEndElement),
        Map.entry("DT", optionalEndElement),
        Map.entry("DD", optionalEndElement),
        Map.entry("TR", optionalEndElement),
        Map.entry("TH", tableCellElement),
        Map.entry("TD", tableCellElement),
        Map.entry("HEAD", headElement),
        Map.entry("OPTION", optionElement),

        // Note: The specification states anchors have
        // a required end element, but browsers generally behave
        // as if it's optional.
        Map.entry("A", optionalEndElement),
        Map.entry("ANCHOR", optionalEndElement)
        // TODO: Keep adding tags here
    );
  }

  /**
   * Constructs a <code>HtmlParser</code>.
   *
   * @param document
   *          A W3C Document instance.
   * @param errorHandler
   *          The error handler.
   * @param publicId
   *          The public ID of the document.
   * @param systemId
   *          The system ID of the document.
   * @deprecated UserAgentContext should be passed in constructor.
   */
  @Deprecated
  public HtmlParser(final Document document, final ErrorHandler errorHandler, final String publicId, final String systemId) {
    this.ucontext = null;
    this.document = document;
    this.errorHandler = errorHandler;
    this.isXML = false;
    this.needRoot = true;
  }

  /**
   * Constructs a <code>HtmlParser</code>.
   *
   * @param ucontext
   *          The user agent context.
   * @param document
   *          An W3C Document instance.
   * @param errorHandler
   *          The error handler.
   * @param publicId
   *          The public ID of the document.
   * @param systemId
   *          The system ID of the document.
   * @param isXML
   */
  public HtmlParser(final UserAgentContext ucontext, final Document document, final ErrorHandler errorHandler, final String publicId,
      final String systemId, final boolean isXML, final boolean needRoot) {
    this.ucontext = ucontext;
    this.document = document;
    this.errorHandler = errorHandler;
    this.isXML = isXML;
    this.needRoot = needRoot;
  }

  /**
   * Constructs a <code>HtmlParser</code>.
   *
   * @param ucontext
   *          The user agent context.
   * @param document
   *          A W3C Document instance.
   */
  public HtmlParser(final UserAgentContext ucontext, final Document document) {
    this.ucontext = ucontext;
    this.document = document;
    this.errorHandler = null;
    this.isXML = false;
    this.needRoot = true;
  }

  public static boolean isDecodeEntities(final String elementName) {
    final ElementInfo einfo = ELEMENT_INFOS.get(elementName.toUpperCase());
    return einfo == null ? true : einfo.decodeEntities;
  }

  private boolean shouldDecodeEntities(final ElementInfo einfo) {
    return isXML || (einfo == null ? true : einfo.decodeEntities);
  }

  /**
   * Parses HTML from an input stream, assuming the character set is ISO-8859-1.
   *
   * @param in
   *          The input stream.
   * @throws IOException
   *           Thrown when there are errors reading the stream.
   * @throws SAXException
   *           Thrown when there are parse errors.
   */
  public void parse(final InputStream in) throws IOException, SAXException, UnsupportedEncodingException {
    this.parse(in, "ISO-8859-1");
  }

  /**
   * Parses HTML from an input stream, using the given character set.
   *
   * @param in
   *          The input stream.
   * @param charset
   *          The character set.
   * @throws IOException
   *           Thrown when there's an error reading from the stream.
   * @throws SAXException
   *           Thrown when there is a parser error.
   * @throws UnsupportedEncodingException
   *           Thrown if the character set is not supported.
   */
  public void parse(final InputStream in, final String charset) throws IOException, SAXException, UnsupportedEncodingException {
    final WritableLineReader reader = new WritableLineReader(new InputStreamReader(in, charset));
    this.parse(reader);
  }

  /**
   * Parses HTML given by a <code>Reader</code>. This method appends nodes to
   * the document provided to the parser.
   *
   * @param reader
   *          An instance of <code>Reader</code>.
   * @throws IOException
   *           Thrown if there are errors reading the input stream.
   * @throws SAXException
   *           Thrown if there are parse errors.
   */
  public void parse(final Reader reader) throws IOException, SAXException {
    this.parse(new LineNumberReader(reader));
  }

  public void parse(final LineNumberReader reader) throws IOException, SAXException {
    final Document doc = this.document;
    this.parse(reader, doc);
  }

  /**
   * This method may be used when the DOM should be built under a given node,
   * such as when <code>innerHTML</code> is used in Javascript.
   *
   * @param reader
   *          A document reader.
   * @param parent
   *          The root node for the parsed DOM.
   * @throws IOException
   * @throws SAXException
   */
  public void parse(final Reader reader, final Node parent) throws IOException, SAXException {
    this.parse(new LineNumberReader(reader), parent);
  }

  /**
   * This method may be used when the DOM should be built under a given node,
   * such as when <code>innerHTML</code> is used in Javascript.
   *
   * @param reader
   *          A LineNumberReader for the document.
   * @param parent
   *          The root node for the parsed DOM.
   * @throws IOException
   * @throws SAXException
   */
  public void parse(final LineNumberReader reader, final Node parent) throws IOException, SAXException {

    // Note: Parser does not clear document. It could be used incrementally.
    try {
      parent.setUserData(MODIFYING_KEY, Boolean.TRUE, null);
      try {
        while (this.parseToken(parent, reader, null, new LinkedList<String>()) != TOKEN_EOD) {
        }
      } catch (final StopException se) {
        throw new SAXException("Unexpected flow exception", se);
      }
    } finally {
      if (QUIRKS_MODE && needRoot) {
        ensureRootElement(parent);
        ensureHeadElement(lastRootElement);
        ensureBodyElement(lastRootElement);
      }
      parent.setUserData(MODIFYING_KEY, Boolean.FALSE, null);
    }

    // dumpTree(parent);
  }

  @SuppressWarnings("unused")
  private static void dumpTree(final Node parent) {
    org.lobobrowser.util.Nodes.forEachNode(parent, (node) -> {
      int depth = 0;
      Node p = node.getParentNode();
      while (p != null) {
        p = p.getParentNode();
        depth++;
      }
      for (int i = 0; i < depth; i++) {
        System.out.print(". ");
      }
      final String textContent = node.getTextContent();
      System.out.println(node.getNodeName() + ":    " + node.getClass().getSimpleName() + " : " + textContent.substring(0, Math.min(5,textContent.length())).trim());
    });
  }

  private static final int TOKEN_EOD = 0;
  private static final int TOKEN_COMMENT = 1;
  private static final int TOKEN_TEXT = 2;
  private static final int TOKEN_BEGIN_ELEMENT = 3;
  private static final int TOKEN_END_ELEMENT = 4;
  private static final int TOKEN_FULL_ELEMENT = 5;
  private static final int TOKEN_BAD = 6;

  private String normalLastTag = null;
  private boolean justReadTagBegin = false;
  private boolean justReadTagEnd = false;

  /**
   * Only set when readAttribute returns false.
   */
  private boolean justReadEmptyElement = false;
  /*
  private final static String[] elementsThatNeedBodyElement = {
    // TODO: More tags
    "P",
    "DIV",
    "SPAN",
    "UL",
    "LI",
    "TABLE",
    "MATHML"
  };
  */
  private static final Set<String> elementsThatDontNeedBodyElement = Set.of(
      // TODO: More tags
      "HTML",
      "HEAD",
      "META",
      "TITLE",
      "LINK",
      "SCRIPT",
      "STYLE",
      "FRAMESET"
  );

  private static final Set<String> elementsThatDontNeedHeadElement = Set.of(
      // TODO: More tags
      "HTML",
      "P",
      "DIV",
      "SPAN",
      "UL",
      "OL",
      "LI",
      "A",
      "IMG",
      "IFRAME",
      "TABLE",
      "TBODY",
      "THEAD",
      "TR",
      "TH",
      "TD",
      "MATHML",
      "FRAMESET"
  );

  private static boolean hasAncestorTag(final Node node, final String tag) {
    if (node == null) {
      return false;
    } else if (tag.equalsIgnoreCase(node.getNodeName())) {
      return true;
    } else {
      return hasAncestorTag(node.getParentNode(), tag);
    }
  }

  private void safeAppendChild(final Node parent, final Node child) {
    Node newParent = parent;
    if (QUIRKS_MODE && needRoot) {
      final String nodeName = child.getNodeName();
      if ("HTML".equalsIgnoreCase(nodeName)) {
        lastRootElement = child;
      } else if ((child instanceof Element) && (depthAtMost(parent, 1)) && (!hasAncestorTag(parent, "HTML"))) {
        ensureRootElement(parent);
        newParent = lastRootElement;
      }
    }

    ensureBodyAppendChild(newParent, child);
  }

  private void ensureRootElement(final Node parent) {
    if (lastRootElement == null) {
      // System.out.println("Inserting HTML");
      lastRootElement = document.createElement("HTML");
      parent.appendChild(lastRootElement);
    }
  }

  private static boolean depthAtMost(final Node n, final int maxDepth) {
    if (maxDepth <= 0) {
      return false;
    } else {
      final Node parent = n.getParentNode();
      return parent == null ? true : depthAtMost(parent, maxDepth - 1);
    }
  }

  private void ensureBodyAppendChild(final Node parent, final Node child) {
    Node newParent = parent;
    if (QUIRKS_MODE && needRoot) {
      // final String nodeName = child.getNodeName();
      final String nodeNameTU = child.getNodeName().toUpperCase();
      if ("BODY".equals(nodeNameTU)) {
        lastBodyElement = child;
        // System.out.println("Found body elem: " + child);
      } else if ("HEAD".equals(nodeNameTU)) {
        lastHeadElement = child;
      } else if ((child instanceof Element) && (depthAtMost(parent, 2))) {
        final boolean dontNeedBody = elementsThatDontNeedBodyElement.contains(nodeNameTU);
        final boolean dontNeedHead = elementsThatDontNeedHeadElement.contains(nodeNameTU);
        if((!hasAncestorTag(parent, "BODY")) && (!dontNeedBody)) {
          ensureBodyElement(parent);
          newParent = lastBodyElement;
        } else if((!hasAncestorTag(parent, "HEAD")) && (!dontNeedHead)) {
          ensureHeadElement(parent);
          newParent = lastHeadElement;
        }
      }
    }
    newParent.appendChild(child);
  }

  private void ensureBodyElement(final Node parent) {
    if (lastBodyElement == null) {
      // System.out.println("Inserting BODY");
      lastBodyElement = document.createElement("BODY");
      parent.appendChild(lastBodyElement);
    }
  }

  private void ensureHeadElement(final Node parent) {
    if (lastHeadElement == null) {
      // System.out.println("Inserting HEAD");
      lastHeadElement = document.createElement("HEAD");
      parent.appendChild(lastHeadElement);
    }
  }

  private final static Pattern doctypePattern = Pattern.compile("(\\S+)\\s+PUBLIC\\s+\"([^\"]*)\"\\s+\"([^\"]*)\".*>");

  /**
   * Parses text followed by one element.
   *
   * @param parent
   * @param reader
   * @param stopAtTagUC
   *          If this tag is encountered, the method throws StopException.
   * @param stopTags
   *          If tags in this set are encountered, the method throws
   *          StopException.
   * @return
   * @throws IOException
   * @throws StopException
   * @throws SAXException
   */
  private final int parseToken(final Node parent, final LineNumberReader reader, final Set<String> stopTags,
      final LinkedList<String> ancestors)
      throws IOException, StopException, SAXException {
    final Document doc = this.document;
    final HTMLDocumentImpl htmlDoc = (HTMLDocumentImpl) doc;
    final StringBuffer textSb = this.readUpToTagBegin(reader);
    if (textSb == null) {
      return TOKEN_EOD;
    }
    if (textSb.length() != 0) {
      // int textLine = reader.getLineNumber();
      final StringBuffer decText = entityDecode(textSb);
      final Node textNode = doc.createTextNode(decText.toString());
      try {
        safeAppendChild(parent, textNode);
      } catch (final DOMException de) {
        if ((parent.getNodeType() != Node.DOCUMENT_NODE) || (de.code != DOMException.HIERARCHY_REQUEST_ERR)) {
          logger.log(Level.WARNING, "parseToken(): Unable to append child to " + parent + ".", de);
        }
      }
    }
    if (this.justReadTagBegin) {
      String tag = this.readTag(parent, reader);
      if (tag == null) {
        return TOKEN_EOD;
      }
      String normalTag = htmlDoc.isXML() ? tag : tag.toUpperCase();
      try {
        if (tag.startsWith("!")) {
          if ("!--".equals(tag)) {
            // int commentLine = reader.getLineNumber();
            final StringBuffer comment = this.passEndOfComment(reader);
            final StringBuffer decText = entityDecode(comment);

            safeAppendChild(parent, doc.createComment(decText.toString()));

            return TOKEN_COMMENT;
          } else if (this.isXML && ("!" + CDATA_START).equals(tag)) {
            final StringBuffer cdata = new StringBuffer();
            readCData(reader, cdata);
            if (cdata.length() > 0) {
              safeAppendChild(parent, doc.createCDATASection(cdata.toString()));
            }
            return TOKEN_TEXT;
          } else if ("!DOCTYPE".equals(tag)) {
            final String doctypeStr = this.parseEndOfTag(reader);
            final Matcher doctypeMatcher = doctypePattern.matcher(doctypeStr);
            if (doctypeMatcher.matches()) {
              final String qName = doctypeMatcher.group(1);
              final String publicId = doctypeMatcher.group(2);
              final String systemId = doctypeMatcher.group(3);
              final DocumentTypeImpl doctype = new DocumentTypeImpl(qName, publicId, systemId);
              htmlDoc.setDoctype(doctype);
              needRoot = false;
            }
            return TOKEN_BAD;
          } else {
            passEndOfTag(reader);
            return TOKEN_BAD;
          }
        } else if (tag.startsWith("/")) {
          tag = tag.substring(1);
          normalTag = normalTag.substring(1);
          this.passEndOfTag(reader);
          return TOKEN_END_ELEMENT;
        } else if (tag.startsWith("?")) {
          tag = tag.substring(1);
          final StringBuffer data = readProcessingInstruction(reader);

          safeAppendChild(parent, doc.createProcessingInstruction(tag, data.toString()));

          return TOKEN_FULL_ELEMENT;
        } else {
          final int localIndex = normalTag.indexOf(':');
          final boolean tagHasPrefix = localIndex > 0;
          final String localName = tagHasPrefix ? normalTag.substring(localIndex + 1) : normalTag;
          Element element = doc.createElement(localName);
          element.setUserData(MODIFYING_KEY, Boolean.TRUE, null);
          try {
            if (!this.justReadTagEnd) {
              while (this.readAttribute(reader, element)) {
                // EMPTY LOOP
              }
            }
            if ((stopTags != null) && stopTags.contains(normalTag)) {
              // Throw before appending to parent.
              // After attributes are set.
              // After MODIFYING_KEY is set.
              throw new StopException(element);
            }
            // Add element to parent before children are added.
            // This is necessary for incremental rendering.
            safeAppendChild(parent, element);
            if (!this.justReadEmptyElement) {
              ElementInfo einfo = ELEMENT_INFOS.get(localName.toUpperCase());
              int endTagType = einfo == null ? ElementInfo.END_ELEMENT_REQUIRED : einfo.endElementType;
              if (endTagType != ElementInfo.END_ELEMENT_FORBIDDEN) {
                boolean childrenOk = einfo == null ? true : einfo.childElementOk;
                Set<String> newStopSet = einfo == null ? null : einfo.stopTags;
                if (newStopSet == null) {
                  if (endTagType == ElementInfo.END_ELEMENT_OPTIONAL) {
                    newStopSet = Set.of(normalTag);
                  }
                }
                if (stopTags != null) {
                  if (newStopSet != null) {
                    final Set<String> newStopSet2 = new HashSet<>();
                    newStopSet2.addAll(stopTags);
                    newStopSet2.addAll(newStopSet);
                    newStopSet = newStopSet2;
                  } else {
                    newStopSet = endTagType == ElementInfo.END_ELEMENT_REQUIRED ? null : stopTags;
                  }
                }
                ancestors.addFirst(normalTag);
                try {
                  for (;;) {
                    try {
                      int token;
                      if ((einfo != null) && einfo.noScriptElement) {
                        final UserAgentContext ucontext = this.ucontext;
                        if ((ucontext == null) || ucontext.isScriptingEnabled()) {
                          token = this.parseForEndTag(parent, reader, tag, false, shouldDecodeEntities(einfo));
                        } else {
                          token = this.parseToken(element, reader, newStopSet, ancestors);
                        }
                      } else {
                        token = childrenOk ? this.parseToken(element, reader, newStopSet, ancestors) : this.parseForEndTag(element, reader,
                            tag, true, shouldDecodeEntities(einfo));
                      }
                      if (token == TOKEN_END_ELEMENT) {
                        final String normalLastTag = this.normalLastTag;
                        if (normalTag.equalsIgnoreCase(normalLastTag)) {
                          return TOKEN_FULL_ELEMENT;
                        } else {
                          final ElementInfo closeTagInfo = ELEMENT_INFOS.get(normalLastTag.toUpperCase());
                          if ((closeTagInfo == null) || (closeTagInfo.endElementType != ElementInfo.END_ELEMENT_FORBIDDEN)) {
                            // TODO: Rather inefficient algorithm, but it's
                            // probably executed infrequently?
                            final Iterator<String> i = ancestors.iterator();
                            if (i.hasNext()) {
                              i.next();
                              while (i.hasNext()) {
                                final String normalAncestorTag = i.next();
                                if (normalLastTag.equals(normalAncestorTag)) {
                                  normalTag = normalLastTag;
                                  return TOKEN_END_ELEMENT;
                                }
                              }
                            }
                          }
                          // TODO: Working here
                        }
                      } else if (token == TOKEN_EOD) {
                        return TOKEN_EOD;
                      }
                    } catch (final StopException se) {
                      // newElement does not have a parent.
                      final Element newElement = se.getElement();
                      tag = newElement.getTagName();
                      normalTag = tag.toUpperCase();
                      // If a subelement throws StopException with
                      // a tag matching the current stop tag, the exception
                      // is rethrown (e.g. <TR><TD>blah<TR><TD>blah)
                      if ((stopTags != null) && stopTags.contains(normalTag)) {
                        throw se;
                      }
                      einfo = ELEMENT_INFOS.get(normalTag);
                      endTagType = einfo == null ? ElementInfo.END_ELEMENT_REQUIRED : einfo.endElementType;
                      childrenOk = einfo == null ? true : einfo.childElementOk;
                      newStopSet = einfo == null ? null : einfo.stopTags;
                      if (newStopSet == null) {
                        if (endTagType == ElementInfo.END_ELEMENT_OPTIONAL) {
                          newStopSet = Set.of(normalTag);
                        }
                      }
                      if ((stopTags != null) && (newStopSet != null)) {
                        final Set<String> newStopSet2 = new HashSet<>();
                        newStopSet2.addAll(stopTags);
                        newStopSet2.addAll(newStopSet);
                        newStopSet = newStopSet2;
                      }
                      ancestors.removeFirst();
                      ancestors.addFirst(normalTag);
                      // Switch element
                      element.setUserData(MODIFYING_KEY, Boolean.FALSE, null);
                      // newElement should have been suspended.
                      element = newElement;
                      // Add to parent
                      safeAppendChild(parent, element);
                      if (this.justReadEmptyElement) {
                        return TOKEN_BEGIN_ELEMENT;
                      }
                    }
                  }
                } finally {
                  ancestors.removeFirst();
                }
              }
            }
            return TOKEN_BEGIN_ELEMENT;
          } finally {
            // This can inform elements to continue with notifications.
            // It can also cause Javascript to be loaded / processed.
            // Update: Elements now use Document.addJob() to delay processing
            element.setUserData(MODIFYING_KEY, Boolean.FALSE, null);
          }
        }
      } finally {
        this.normalLastTag = normalTag;
      }
    } else {
      this.normalLastTag = null;
      return TOKEN_TEXT;
    }
  }

  /**
   * Reads text until the beginning of the next tag. Leaves the reader offset
   * past the opening angle bracket. Returns null only on EOF.
   */
  private final StringBuffer readUpToTagBegin(final LineNumberReader reader) throws IOException, SAXException {
    StringBuffer sb = null;
    int intCh;
    while ((intCh = reader.read()) != -1) {
      final char ch = (char) intCh;
      if (ch == '<') {
        this.justReadTagBegin = true;
        this.justReadTagEnd = false;
        this.justReadEmptyElement = false;
        if (sb == null) {
          sb = new StringBuffer(0);
        }
        return sb;
      }
      if (sb == null) {
        sb = new StringBuffer();
      }
      sb.append(ch);
    }
    this.justReadTagBegin = false;
    this.justReadTagEnd = false;
    this.justReadEmptyElement = false;
    return sb;
  }

  /**
   * Assumes that the content is completely made up of text, and parses until an
   * ending tag is found.
   *
   * @param parent
   * @param reader
   * @param tagName
   * @return
   * @throws IOException
   */
  private final int parseForEndTag(Node parent, final LineNumberReader reader, final String tagName, final boolean addTextNode,
      final boolean decodeEntities)
      throws IOException, SAXException {
    int intCh;
    int pendingCh = NO_PENDING_CHAR;
    final StringBuffer text = addTextNode ? new StringBuffer() : null;
    final StringBuffer sb = addTextNode ? new StringBuffer() : null;
    while ((intCh = (pendingCh != NO_PENDING_CHAR) ? pendingCh : reader.read()) != -1) {
      pendingCh = NO_PENDING_CHAR;
      char ch = (char) intCh;
      if (ch == '<') {
        intCh = reader.read();
        if (intCh != -1) {
          ch = (char) intCh;
          if (ch == '/') {
            final StringBuffer tempBuffer = new StringBuffer();
            INNER: while ((intCh = reader.read()) != -1) {
              ch = (char) intCh;
              if (ch == '>') {
                final String thisTag = tempBuffer.toString().trim();
                if (thisTag.equalsIgnoreCase(tagName)) {
                  this.justReadTagBegin = false;
                  this.justReadTagEnd = true;
                  this.justReadEmptyElement = false;
                  this.normalLastTag = thisTag;
                  if (addTextNode) {
                    appendTextNode(parent, text, sb, decodeEntities);
                  }
                  return TOKEN_END_ELEMENT;
                } else {
                  if (addTextNode) {
                    tempBuffer.append(ch);
                  }
                  break INNER;
                }
              } else if (ch == '<') {
                pendingCh = intCh;
                break INNER;
              } else {
                tempBuffer.append(ch);
              }
            }
            if (addTextNode) {
              sb.append("</");
              sb.append(tempBuffer);
            }
            if (intCh == -1) {
              pendingCh = -1;
            }
          } else if (ch == '!' && isXML) {
            int matched = 0;
            int next = -1;
            while (matched < CDATA_START.length()) {
              next = reader.read();
              if (next != CDATA_START.charAt(matched)) {
                break;
              }
              matched++;
            }
            if (matched == CDATA_START.length()) {
              if (addTextNode) {
                text.append(decodeEntities ? entityDecode(sb) : sb);
                sb.setLength(0);
              }
              if (!readCData(reader, text)) {
                pendingCh = -1;
              }
            } else {
              if (addTextNode) {
                sb.append("<!");
                sb.append(CDATA_START, 0, matched);
              }
              pendingCh = next;
            }
          } else {
            if (addTextNode) {
              sb.append('<');
            }
            pendingCh = intCh;
          }
        } else {
          if (addTextNode) {
            sb.append('<');
          }
          pendingCh = -1;
        }
      } else {
        if (addTextNode) {
          sb.append(ch);
        }
      }
    }
    this.justReadTagBegin = false;
    this.justReadTagEnd = false;
    this.justReadEmptyElement = false;
    if (addTextNode) {
      appendTextNode(parent, text, sb, decodeEntities);
    }
    return HtmlParser.TOKEN_EOD;
  }

  private void appendTextNode(final Node parent, final StringBuffer text, final StringBuffer pendingRaw, final boolean decodeEntities)
      throws SAXException {
    text.append(decodeEntities ? entityDecode(pendingRaw) : pendingRaw);
    if (text.length() != 0) {
      safeAppendChild(parent, this.document.createTextNode(text.toString()));
    }
  }

  private static boolean readCData(final LineNumberReader reader, final StringBuffer sb) throws IOException {
    int pendingBrackets = 0;
    int intCh;
    while ((intCh = reader.read()) != -1) {
      final char ch = (char) intCh;
      if (ch == ']') {
        pendingBrackets++;
      } else if (ch == '>' && pendingBrackets >= 2) {
        appendBrackets(sb, pendingBrackets - 2);
        return true;
      } else {
        appendBrackets(sb, pendingBrackets);
        pendingBrackets = 0;
        if (sb != null) {
          sb.append(ch);
        }
      }
    }
    appendBrackets(sb, pendingBrackets);
    return false;
  }

  private static void appendBrackets(final StringBuffer sb, final int count) {
    if (sb == null) {
      return;
    }
    for (int i = 0; i < count; i++) {
      sb.append(']');
    }
  }

  /**
   * The reader offset should be
   *
   * @param reader
   * @return
   */
  private final String readTag(final Node parent, final LineNumberReader reader) throws IOException {
    final StringBuffer sb = new StringBuffer();
    int chInt;
    chInt = reader.read();
    if (chInt != -1) {
      boolean cont = true;
      char ch;
      LOOP: for (;;) {
        ch = (char) chInt;
        if (Character.isLetter(ch)) {
          // Speed up normal case
          break LOOP;
        } else if (ch == '!') {
          sb.append('!');
          chInt = reader.read();
          if (chInt != -1) {
            ch = (char) chInt;
            if (ch == '-') {
              sb.append('-');
              chInt = reader.read();
              if (chInt != -1) {
                ch = (char) chInt;
                if (ch == '-') {
                  sb.append('-');
                  cont = false;
                }
              } else {
                cont = false;
              }
            } else if (ch == '[' && this.isXML) {
              sb.append('[');
              int matched = 1;
              while (matched < CDATA_START.length()) {
                chInt = reader.read();
                if (chInt == -1) {
                  cont = false;
                  break;
                }
                ch = (char) chInt;
                if (ch != CDATA_START.charAt(matched)) {
                  break;
                }
                sb.append(ch);
                matched++;
              }
              if (matched == CDATA_START.length()) {
                cont = false;
              }
            }
          } else {
            cont = false;
          }
        } else if (ch == '/') {
          sb.append(ch);
          chInt = reader.read();
          if (chInt != -1) {
            ch = (char) chInt;
          } else {
            cont = false;
          }
        } else if (ch == '<') {
          final StringBuffer ltText = new StringBuffer(3);
          ltText.append('<');
          while ((chInt = reader.read()) == '<') {
            ltText.append('<');
          }
          final Document doc = this.document;
          final Node textNode = doc.createTextNode(ltText.toString());
          try {
            parent.appendChild(textNode);
          } catch (final DOMException de) {
            if ((parent.getNodeType() != Node.DOCUMENT_NODE) || (de.code != DOMException.HIERARCHY_REQUEST_ERR)) {
              logger.log(Level.WARNING, "parseToken(): Unable to append child to " + parent + ".", de);
            }
          }
          if (chInt == -1) {
            cont = false;
          } else {
            continue LOOP;
          }
        } else if (Character.isWhitespace(ch)) {
          final StringBuffer ltText = new StringBuffer();
          ltText.append('<');
          ltText.append(ch);
          while ((chInt = reader.read()) != -1) {
            ch = (char) chInt;
            if (ch == '<') {
              chInt = reader.read();
              break;
            }
            ltText.append(ch);
          }
          final Document doc = this.document;
          final Node textNode = doc.createTextNode(ltText.toString());
          try {
            parent.appendChild(textNode);
          } catch (final DOMException de) {
            if ((parent.getNodeType() != Node.DOCUMENT_NODE) || (de.code != DOMException.HIERARCHY_REQUEST_ERR)) {
              logger.log(Level.WARNING, "parseToken(): Unable to append child to " + parent + ".", de);
            }
          }
          if (chInt == -1) {
            cont = false;
          } else {
            continue LOOP;
          }
        }
        break LOOP;
      }
      if (cont) {
        boolean lastCharSlash = false;
        for (;;) {
          if (Character.isWhitespace(ch)) {
            break;
          } else if (ch == '>') {
            this.justReadTagEnd = true;
            this.justReadTagBegin = false;
            this.justReadEmptyElement = lastCharSlash;
            final String tag = sb.toString();
            return tag;
          } else if (ch == '/') {
            lastCharSlash = true;
          } else {
            if (lastCharSlash) {
              sb.append('/');
            }
            lastCharSlash = false;
            sb.append(ch);
          }
          chInt = reader.read();
          if (chInt == -1) {
            break;
          }
          ch = (char) chInt;
        }
      }
    }
    if (sb.length() > 0) {
      this.justReadTagEnd = false;
      this.justReadTagBegin = false;
      this.justReadEmptyElement = false;
    }
    final String tag = sb.toString();
    return tag;
  }

  private final StringBuffer passEndOfComment(final LineNumberReader reader) throws IOException {
    if (this.justReadTagEnd) {
      return new StringBuffer(0);
    }
    final StringBuffer sb = new StringBuffer();
    OUTER: for (;;) {
      int chInt = reader.read();
      if (chInt == -1) {
        break OUTER;
      }
      char ch = (char) chInt;
      if (ch == '-') {
        chInt = reader.read();
        if (chInt == -1) {
          sb.append(ch);
          break OUTER;
        }
        ch = (char) chInt;
        if (ch == '-') {
          StringBuffer extra = null;
          INNER: for (;;) {
            chInt = reader.read();
            if (chInt == -1) {
              if (extra != null) {
                sb.append(extra.toString());
              }
              break OUTER;
            }
            ch = (char) chInt;
            if (ch == '>') {
              this.justReadTagBegin = false;
              this.justReadTagEnd = true;
              return sb;
            } else if (ch == '-') {
              // Allow any number of dashes at the end
              if (extra == null) {
                extra = new StringBuffer();
                extra.append("--");
              }
              extra.append("-");
            } else if (Character.isWhitespace(ch)) {
              if (extra == null) {
                extra = new StringBuffer();
                extra.append("--");
              }
              extra.append(ch);
            } else {
              if (extra != null) {
                sb.append(extra.toString());
              }
              sb.append(ch);
              break INNER;
            }
          }
        } else {
          sb.append('-');
          sb.append(ch);
        }
      } else {
        sb.append(ch);
      }
    }
    if (sb.length() > 0) {
      this.justReadTagBegin = false;
      this.justReadTagEnd = false;
    }
    return sb;
  }

  private final String parseEndOfTag(final Reader reader) throws IOException {
    if (this.justReadTagEnd) {
      return "";
    }
    StringBuilder result = new StringBuilder();
    boolean readSomething = false;
    for (;;) {
      final int chInt = reader.read();
      if (chInt == -1) {
        break;
      }
      result.append((char) chInt);
      readSomething = true;
      final char ch = (char) chInt;
      if (ch == '>') {
        this.justReadTagEnd = true;
        this.justReadTagBegin = false;
        return result.toString();
      }
    }
    if (readSomething) {
      this.justReadTagBegin = false;
      this.justReadTagEnd = false;
    }
    return result.toString();
  }

  private final void passEndOfTag(final Reader reader) throws IOException {
    if (this.justReadTagEnd) {
      return;
    }
    boolean readSomething = false;
    for (;;) {
      final int chInt = reader.read();
      if (chInt == -1) {
        break;
      }
      readSomething = true;
      final char ch = (char) chInt;
      if (ch == '>') {
        this.justReadTagEnd = true;
        this.justReadTagBegin = false;
        return;
      }
    }
    if (readSomething) {
      this.justReadTagBegin = false;
      this.justReadTagEnd = false;
    }
  }

  private final StringBuffer readProcessingInstruction(final LineNumberReader reader) throws IOException {
    final StringBuffer pidata = new StringBuffer();
    if (this.justReadTagEnd) {
      return pidata;
    }
    int ch;
    for (ch = reader.read(); (ch != -1) && (ch != '>'); ch = reader.read()) {
      pidata.append((char) ch);
    }
    this.justReadTagBegin = false;
    this.justReadTagEnd = ch != -1;
    return pidata;
  }

  private final boolean readAttribute(final LineNumberReader reader, final Element element) throws IOException, SAXException {
    if (this.justReadTagEnd) {
      return false;
    }

    // Read attribute name up to '=' character.
    // May read several attribute names without explicit values.

    StringBuffer attributeName = null;
    boolean blankFound = false;
    boolean lastCharSlash = false;
    for (;;) {
      final int chInt = reader.read();
      if (chInt == -1) {
        if ((attributeName != null) && (attributeName.length() != 0)) {
          final String attributeNameStr = attributeName.toString();
          element.setAttribute(attributeNameStr, attributeNameStr);
          attributeName.setLength(0);
        }
        this.justReadTagBegin = false;
        this.justReadTagEnd = false;
        this.justReadEmptyElement = false;
        return false;
      }
      final char ch = (char) chInt;
      if (ch == '=') {
        lastCharSlash = false;
        blankFound = false;
        break;
      } else if (ch == '>') {
        if ((attributeName != null) && (attributeName.length() != 0)) {
          final String attributeNameStr = attributeName.toString();
          element.setAttribute(attributeNameStr, attributeNameStr);
        }
        this.justReadTagBegin = false;
        this.justReadTagEnd = true;
        this.justReadEmptyElement = lastCharSlash;
        return false;
      } else if (ch == '/') {
        blankFound = true;
        lastCharSlash = true;
      } else if (Character.isWhitespace(ch)) {
        lastCharSlash = false;
        blankFound = true;
      } else {
        lastCharSlash = false;
        if (blankFound) {
          blankFound = false;
          if ((attributeName != null) && (attributeName.length() != 0)) {
            final String attributeNameStr = attributeName.toString();
            element.setAttribute(attributeNameStr, attributeNameStr);
            attributeName.setLength(0);
          }
        }
        if (attributeName == null) {
          attributeName = new StringBuffer(6);
        }
        attributeName.append(ch);
      }
    }
    // Read blanks up to open quote or first non-blank.
    StringBuffer attributeValue = null;
    int openQuote = -1;
    for (;;) {
      final int chInt = reader.read();
      if (chInt == -1) {
        break;
      }
      final char ch = (char) chInt;
      if (ch == '>') {
        if ((attributeName != null) && (attributeName.length() != 0)) {
          final String attributeNameStr = attributeName.toString();
          element.setAttribute(attributeNameStr, attributeNameStr);
        }
        this.justReadTagBegin = false;
        this.justReadTagEnd = true;
        this.justReadEmptyElement = lastCharSlash;
        return false;
      } else if (ch == '/') {
        lastCharSlash = true;
      } else if (Character.isWhitespace(ch)) {
        lastCharSlash = false;
      } else {
        if (ch == '"') {
          openQuote = '"';
        } else if (ch == '\'') {
          openQuote = '\'';
        } else {
          openQuote = -1;
          attributeValue = new StringBuffer(6);
          if (lastCharSlash) {
            attributeValue.append('/');
          }
          attributeValue.append(ch);
        }
        lastCharSlash = false;
        break;
      }
    }

    // Read attribute value

    for (;;) {
      final int chInt = reader.read();
      if (chInt == -1) {
        break;
      }
      final char ch = (char) chInt;
      if ((openQuote != -1) && (ch == openQuote)) {
        lastCharSlash = false;
        if (attributeName != null) {
          final String attributeNameStr = attributeName.toString();
          if (attributeValue == null) {
            // Quotes are closed. There's a distinction
            // between blank values and null in HTML, as
            // processed by major browsers.
            element.setAttribute(attributeNameStr, "");
          } else {
            final StringBuffer actualAttributeValue = entityDecode(attributeValue);
            element.setAttribute(attributeNameStr, actualAttributeValue.toString());
          }
        }
        this.justReadTagBegin = false;
        this.justReadTagEnd = false;
        return true;
      } else if ((openQuote == -1) && (ch == '>')) {
        if (attributeName != null) {
          final String attributeNameStr = attributeName.toString();
          if (attributeValue == null) {
            element.setAttribute(attributeNameStr, null);
          } else {
            final StringBuffer actualAttributeValue = entityDecode(attributeValue);
            element.setAttribute(attributeNameStr, actualAttributeValue.toString());
          }
        }
        this.justReadTagBegin = false;
        this.justReadTagEnd = true;
        this.justReadEmptyElement = lastCharSlash;
        return false;
      } else if ((openQuote == -1) && Character.isWhitespace(ch)) {
        lastCharSlash = false;
        if (attributeName != null) {
          final String attributeNameStr = attributeName.toString();
          if (attributeValue == null) {
            element.setAttribute(attributeNameStr, null);
          } else {
            final StringBuffer actualAttributeValue = entityDecode(attributeValue);
            element.setAttribute(attributeNameStr, actualAttributeValue.toString());
          }
        }
        this.justReadTagBegin = false;
        this.justReadTagEnd = false;
        return true;
      } else {
        if (attributeValue == null) {
          attributeValue = new StringBuffer(6);
        }
        if (lastCharSlash) {
          attributeValue.append('/');
        }
        lastCharSlash = false;
        attributeValue.append(ch);
      }
    }
    this.justReadTagBegin = false;
    this.justReadTagEnd = false;
    if (attributeName != null) {
      final String attributeNameStr = attributeName.toString();
      if (attributeValue == null) {
        element.setAttribute(attributeNameStr, null);
      } else {
        final StringBuffer actualAttributeValue = entityDecode(attributeValue);
        element.setAttribute(attributeNameStr, actualAttributeValue.toString());
      }
    }
    return false;
  }

  private final static StringBuffer entityDecode(final StringBuffer rawText) throws org.xml.sax.SAXException {
    int startIdx = 0;
    StringBuffer sb = null;
    for (;;) {
      final int ampIdx = rawText.indexOf("&", startIdx);
      if (ampIdx == -1) {
        if (sb == null) {
          return rawText;
        } else {
          sb.append(rawText.substring(startIdx));
          return sb;
        }
      }
      if (sb == null) {
        sb = new StringBuffer();
      }
      sb.append(rawText.substring(startIdx, ampIdx));
      final int colonIdx = rawText.indexOf(";", ampIdx);
      if (colonIdx == -1) {
        sb.append('&');
        startIdx = ampIdx + 1;
        continue;
      }
      final String spec = rawText.substring(ampIdx + 1, colonIdx);
      if (spec.startsWith("#")) {
        final String number = spec.substring(1).toLowerCase();
        int decimal;
        try {
          if (number.startsWith("x")) {
            decimal = Integer.parseInt(number.substring(1), 16);
          } else {
            decimal = Integer.parseInt(number);
          }
        } catch (final NumberFormatException nfe) {
          logger.log(Level.WARNING, "entityDecode()", nfe);
          decimal = 0;
        }
        sb.append((char) decimal);
      } else {
        final int chInt = getEntityChar(spec);
        if (chInt == -1) {
          sb.append('&');
          sb.append(spec);
          sb.append(';');
        } else {
          sb.append((char) chInt);
        }
      }
      startIdx = colonIdx + 1;
    }
  }

  private final static int getEntityChar(final String spec) {
    // TODO: Declared entities
    Character c = ENTITIES.get(spec);
    if (c == null) {
      final String specTL = spec.toLowerCase();
      c = ENTITIES.get(specTL);
      if (c == null) {
        return -1;
      }
    }
    return c.charValue();
  }
}
