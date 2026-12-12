package org.lobobrowser.js;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.main.PlatformInit;

/**
 * Beautifies Javascript source code when the browser is running with the
 * {@code -debug} switch, so that stack traces are easier to analyse.
 * <p>
 * This is a purely lexical formatter implemented in Java (no scripting
 * engine is involved): the source is tokenized and re-emitted with
 * indentation, without building a parse tree. Tokens that must never be
 * altered - string literals, regular-expression literals, comments and
 * ES6 template literals (including their {@code ${...}} interpolations) -
 * are copied verbatim. Multi-character ES6+ operators ({@code =>},
 * {@code ?.}, {@code ??}, logical-assignment and exponent operators) are
 * recognized as single tokens so that they are never split apart.
 */
public final class JSBeautifier {
  private static final Logger logger = Logger.getLogger(JSBeautifier.class.getName());

  private JSBeautifier() {
  }

  /**
   * Returns the beautified source when debugging is enabled, and the source
   * unchanged otherwise.
   */
  public static String beautifyIfDebug(final String source) {
    if ((source == null) || !PlatformInit.getInstance().debugOn) {
      return source;
    }
    return beautify(source);
  }

  public static String beautify(final String source) {
    if (source == null) {
      return null;
    }
    try {
      final Formatter formatter = new Formatter();
      final Lexer lexer = new Lexer(source);
      Token token;
      while ((token = lexer.nextToken()) != null) {
        formatter.emit(token);
      }
      return formatter.result();
    } catch (final RuntimeException err) {
      logger.log(Level.WARNING, "Unable to beautify Javascript code; using the original source", err);
      return source;
    }
  }

  // ------------------------------------------------------------------
  // Lexer
  // ------------------------------------------------------------------

  private enum Kind {
    IDENT, NUMBER, STRING, TEMPLATE, REGEX, COMMENT_LINE, COMMENT_BLOCK, PUNCT
  }

  private static final class Token {
    final Kind kind;
    final String text;
    /** Number of line terminators in the whitespace before this token. */
    final int newlinesBefore;

    Token(final Kind kind, final String text, final int newlinesBefore) {
      this.kind = kind;
      this.text = text;
      this.newlinesBefore = newlinesBefore;
    }

    boolean isPunct(final String s) {
      return (kind == Kind.PUNCT) && text.equals(s);
    }

    boolean isIdent(final String s) {
      return (kind == Kind.IDENT) && text.equals(s);
    }
  }

  private static final String[] PUNCTUATORS_4 = { ">>>=" };
  private static final String[] PUNCTUATORS_3 = { "===", "!==", ">>>", "**=", "<<=", ">>=", "&&=", "||=", "??=", "..." };
  private static final String[] PUNCTUATORS_2 = { "=>", "==", "!=", "<=", ">=", "&&", "||", "??", "?.", "**", "<<", ">>",
      "++", "--", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=" };

  /** Keywords after which a '/' starts a regular expression literal. */
  private static final Set<String> REGEX_PREFIX_KEYWORDS = new HashSet<>(Arrays.asList("return", "throw", "typeof", "void",
      "delete", "new", "in", "instanceof", "of", "case", "yield", "await", "do", "else", "default"));

  /** Reserved words that cannot end an expression (used for operand-end tests). */
  private static final Set<String> NON_ENDING_KEYWORDS = new HashSet<>(Arrays.asList("break", "case", "catch", "class",
      "const", "continue", "debugger", "default", "delete", "do", "else", "export", "extends", "finally", "for",
      "function", "if", "import", "in", "instanceof", "new", "return", "switch", "throw", "typeof", "var", "void",
      "while", "with", "yield", "await", "enum"));

  private static boolean isLineTerminator(final char c) {
    return (c == '\n') || (c == '\r') || (c == 0x2028) || (c == 0x2029);
  }

  private static boolean isIdentStart(final char c) {
    return Character.isLetter(c) || (c == '$') || (c == '_');
  }

  private static boolean isIdentPart(final char c) {
    return Character.isLetterOrDigit(c) || (c == '$') || (c == '_') || (c == '\u200c') || (c == '\u200d')
        || Character.isJavaIdentifierPart(c);
  }

  private static boolean isDigit(final char c) {
    return (c >= '0') && (c <= '9');
  }

  /** End index (exclusive) of the identifier starting at {@code start}. */
  private static int scanIdentifierEnd(final String src, int i) {
    final int n = src.length();
    while (i < n) {
      final char c = src.charAt(i);
      if ((c == '\\') && (i + 1 < n) && (src.charAt(i + 1) == 'u')) {
        // Unicode escape (backslash-u) in an identifier.
        int j = i + 2;
        if ((j < n) && (src.charAt(j) == '{')) {
          while ((j < n) && (src.charAt(j) != '}')) {
            j++;
          }
          i = (j < n) ? j + 1 : n;
        } else {
          j = Math.min(n, j + 4);
          i = j;
        }
      } else if (isIdentPart(c)) {
        i++;
      } else {
        break;
      }
    }
    return i;
  }

  /** End index (exclusive) of the string literal starting at {@code start}. */
  private static int scanStringEnd(final String src, final int start) {
    final char quote = src.charAt(start);
    final int n = src.length();
    int i = start + 1;
    while (i < n) {
      final char c = src.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (c == quote) {
        return i + 1;
      } else if (isLineTerminator(c)) {
        return i;
      } else {
        i++;
      }
    }
    return n;
  }

  /**
   * End index (exclusive) of the regex literal starting at {@code start},
   * or -1 if there is no closing '/' on this line (then it is not a regex).
   */
  private static int scanRegexEnd(final String src, final int start) {
    final int n = src.length();
    int i = start + 1;
    boolean inClass = false;
    while (i < n) {
      final char c = src.charAt(i);
      if (isLineTerminator(c)) {
        return -1;
      } else if (c == '\\') {
        i += 2;
        continue;
      } else if (c == '[') {
        inClass = true;
      } else if (c == ']') {
        inClass = false;
      } else if ((c == '/') && !inClass) {
        i++;
        while ((i < n) && isIdentPart(src.charAt(i))) {
          i++;
        }
        return i;
      }
      i++;
    }
    return -1;
  }

  /** End index (exclusive) of the number starting at {@code start}. */
  private static int scanNumberEnd(final String src, final int start) {
    final int n = src.length();
    int i = start;
    if (src.charAt(i) == '0' && (i + 1 < n)) {
      final char p = src.charAt(i + 1);
      if ((p == 'x') || (p == 'X') || (p == 'b') || (p == 'B') || (p == 'o') || (p == 'O')) {
        i += 2;
        while ((i < n) && (Character.isLetterOrDigit(src.charAt(i)) || (src.charAt(i) == '_'))) {
          i++;
        }
        return i;
      }
    }
    if (src.charAt(i) != '.') {
      while ((i < n) && (isDigit(src.charAt(i)) || (src.charAt(i) == '_'))) {
        i++;
      }
    }
    if ((i < n) && (src.charAt(i) == '.')) {
      i++;
      while ((i < n) && (isDigit(src.charAt(i)) || (src.charAt(i) == '_'))) {
        i++;
      }
    }
    if ((i < n) && ((src.charAt(i) == 'e') || (src.charAt(i) == 'E'))) {
      int j = i + 1;
      if ((j < n) && ((src.charAt(j) == '+') || (src.charAt(j) == '-'))) {
        j++;
      }
      if ((j < n) && isDigit(src.charAt(j))) {
        i = j;
        while ((i < n) && (isDigit(src.charAt(i)) || (src.charAt(i) == '_'))) {
          i++;
        }
      }
    }
    if ((i < n) && (src.charAt(i) == 'n')) {
      i++;
    }
    return i;
  }

  /**
   * End index (exclusive) of the template literal starting at {@code start}.
   * The whole literal - including nested {@code ${...}} interpolations and
   * templates nested inside them - is returned verbatim.
   */
  private static int scanTemplateEnd(final String src, final int start) {
    final int n = src.length();
    int i = start + 1;
    while (i < n) {
      final char c = src.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (c == '`') {
        return i + 1;
      } else if ((c == '$') && (i + 1 < n) && (src.charAt(i + 1) == '{')) {
        i = scanInterpolationEnd(src, i + 2);
      } else {
        i++;
      }
    }
    return n;
  }

  /** Scans a {@code ${...}} interpolation; {@code start} is just after {@code ${}. */
  private static int scanInterpolationEnd(final String src, int i) {
    final int n = src.length();
    int braceDepth = 1;
    boolean operandEnd = false;
    while (i < n) {
      final char c = src.charAt(i);
      if (Character.isWhitespace(c) || isLineTerminator(c)) {
        i++;
      } else if ((c == '/') && (i + 1 < n) && (src.charAt(i + 1) == '/')) {
        i = scanLineCommentEnd(src, i);
      } else if ((c == '/') && (i + 1 < n) && (src.charAt(i + 1) == '*')) {
        i = scanBlockCommentEnd(src, i);
      } else if ((c == '\'') || (c == '"')) {
        i = scanStringEnd(src, i);
        operandEnd = true;
      } else if (c == '`') {
        i = scanTemplateEnd(src, i);
        operandEnd = true;
      } else if (c == '/') {
        if (!operandEnd) {
          final int end = scanRegexEnd(src, i);
          if (end >= 0) {
            i = end;
            operandEnd = true;
            continue;
          }
        }
        i += ((i + 1 < n) && (src.charAt(i + 1) == '=')) ? 2 : 1;
        operandEnd = false;
      } else if (isIdentStart(c) || ((c == '\\') && (i + 1 < n) && (src.charAt(i + 1) == 'u'))) {
        final int end = scanIdentifierEnd(src, i);
        operandEnd = !NON_ENDING_KEYWORDS.contains(src.substring(i, end));
        i = end;
      } else if (isDigit(c) || ((c == '.') && (i + 1 < n) && isDigit(src.charAt(i + 1)))) {
        i = scanNumberEnd(src, i);
        operandEnd = true;
      } else if (c == '{') {
        braceDepth++;
        operandEnd = false;
        i++;
      } else if (c == '}') {
        braceDepth--;
        i++;
        if (braceDepth == 0) {
          return i;
        }
        operandEnd = true;
      } else if (c == ')') {
        operandEnd = true;
        i++;
      } else if (c == ']') {
        operandEnd = true;
        i++;
      } else {
        // Any other punctuation/operator: the remainder of the interpolation
        // is copy-only, so exact tokenization does not matter here.
        operandEnd = false;
        i++;
      }
    }
    return n;
  }

  private static int scanLineCommentEnd(final String src, final int start) {
    final int n = src.length();
    int i = start + 2;
    while ((i < n) && !isLineTerminator(src.charAt(i))) {
      i++;
    }
    return i;
  }

  private static int scanBlockCommentEnd(final String src, final int start) {
    final int n = src.length();
    int i = start + 2;
    while ((i + 1 < n) && !((src.charAt(i) == '*') && (src.charAt(i + 1) == '/'))) {
      i++;
    }
    return (i + 1 < n) ? i + 2 : n;
  }

  private static boolean regexAllowedAfter(final Token prev) {
    if (prev == null) {
      return true;
    }
    switch (prev.kind) {
      case NUMBER:
      case STRING:
      case TEMPLATE:
      case REGEX:
        return false;
      case IDENT:
        return REGEX_PREFIX_KEYWORDS.contains(prev.text);
      default: // PUNCT
        // ')' ']' '++' '--' can only be followed by division. After '}'
        // (block vs. object is ambiguous to a lexer) prefer regex: a
        // misread division still re-emits the same characters, whereas a
        // regex misread as division would corrupt the pattern.
        return !(prev.text.equals(")") || prev.text.equals("]") || prev.text.equals("++") || prev.text.equals("--"));
    }
  }

  /** Length of the punctuator at {@code pos}, 0 if none (single char is handled by caller). */
  private static int punctuatorLengthAt(final String src, final int pos) {
    for (final String p : PUNCTUATORS_4) {
      if (src.startsWith(p, pos)) {
        return 4;
      }
    }
    for (final String p : PUNCTUATORS_3) {
      if (src.startsWith(p, pos)) {
        return 3;
      }
    }
    for (final String p : PUNCTUATORS_2) {
      if (src.startsWith(p, pos)) {
        if (p.equals("?.")) {
          // '? .' followed by a digit is a ternary '?' plus a '.5' number.
          final int after = pos + 2;
          if ((after < src.length()) && isDigit(src.charAt(after))) {
            continue;
          }
        }
        return 2;
      }
    }
    return 0;
  }

  private static final class Lexer {
    private final String src;
    private int pos;
    private Token prevSig;

    Lexer(final String src) {
      this.src = src;
    }

    Token nextToken() {
      final int n = src.length();
      int newlines = 0;
      while (pos < n) {
        final char c = src.charAt(pos);
        if (c == '\r') {
          newlines++;
          pos++;
          if ((pos < n) && (src.charAt(pos) == '\n')) {
            pos++;
          }
        } else if ((c == '\n') || (c == 0x2028) || (c == 0x2029)) {
          newlines++;
          pos++;
        } else if (Character.isWhitespace(c)) {
          pos++;
        } else {
          break;
        }
      }
      if (pos >= n) {
        return null;
      }
      final int start = pos;
      final char c = src.charAt(pos);
      final Token token;
      if ((start == 0) && src.startsWith("#!", pos)) {
        pos = scanLineCommentEnd(src, pos);
        token = new Token(Kind.COMMENT_LINE, src.substring(start, pos), newlines);
      } else if (src.startsWith("//", pos)) {
        pos = scanLineCommentEnd(src, pos);
        token = new Token(Kind.COMMENT_LINE, src.substring(start, pos), newlines);
      } else if (src.startsWith("/*", pos)) {
        pos = scanBlockCommentEnd(src, pos);
        token = new Token(Kind.COMMENT_BLOCK, src.substring(start, pos), newlines);
      } else if ((c == '\'') || (c == '"')) {
        pos = scanStringEnd(src, pos);
        token = new Token(Kind.STRING, src.substring(start, pos), newlines);
      } else if (c == '`') {
        pos = scanTemplateEnd(src, pos);
        token = new Token(Kind.TEMPLATE, src.substring(start, pos), newlines);
      } else if ((c == '/') && regexAllowedAfter(prevSig)) {
        final int end = scanRegexEnd(src, pos);
        if (end >= 0) {
          pos = end;
          token = new Token(Kind.REGEX, src.substring(start, pos), newlines);
        } else {
          token = punctuatorAfter(start, newlines);
        }
      } else if (isDigit(c) || ((c == '.') && (pos + 1 < n) && isDigit(src.charAt(pos + 1)))) {
        pos = scanNumberEnd(src, pos);
        token = new Token(Kind.NUMBER, src.substring(start, pos), newlines);
      } else if ((c == '#') && (pos + 1 < n) && isIdentStart(src.charAt(pos + 1))) {
        pos = scanIdentifierEnd(src, pos + 1);
        token = new Token(Kind.IDENT, src.substring(start, pos), newlines);
      } else if (isIdentStart(c) || ((c == '\\') && (pos + 1 < n) && (src.charAt(pos + 1) == 'u'))) {
        pos = scanIdentifierEnd(src, pos);
        token = new Token(Kind.IDENT, src.substring(start, pos), newlines);
      } else {
        token = punctuatorAfter(start, newlines);
      }
      if ((token.kind != Kind.COMMENT_LINE) && (token.kind != Kind.COMMENT_BLOCK)) {
        prevSig = token;
      }
      return token;
    }

    private Token punctuatorAfter(final int start, final int newlines) {
      int len = punctuatorLengthAt(src, start);
      if (len == 0) {
        len = 1;
      }
      pos = start + len;
      return new Token(Kind.PUNCT, src.substring(start, pos), newlines);
    }
  }

  // ------------------------------------------------------------------
  // Formatter
  // ------------------------------------------------------------------

  private static final Set<String> RESTRICTED_KEYWORDS = new HashSet<>(
      Arrays.asList("return", "throw", "break", "continue", "yield"));
  private static final Set<String> SPACE_BEFORE_PAREN_KEYWORDS = new HashSet<>(
      Arrays.asList("if", "for", "while", "switch", "catch", "with", "typeof", "void", "delete", "new", "in",
          "instanceof", "await", "yield", "import", "function"));
  /** Control-flow headers whose closing ')' is followed by a statement. */
  private static final Set<String> CONTROL_PAREN_KEYWORDS = new HashSet<>(
      Arrays.asList("if", "for", "while", "with", "switch", "catch"));
  /** Punctuators that are binary/assignment operators in any context. */
  private static final Set<String> BINARY_PUNCT = new HashSet<>(Arrays.asList("=", "+=", "-=", "*=", "/=", "%=", "**=",
      "&=", "|=", "^=", "<<=", ">>=", ">>>=", "&&=", "||=", "??=", "==", "!=", "===", "!==", "<=", ">=", "&&", "||",
      "??", "**", "<<", ">>", "&", "|", "^", "%", "<", ">", "=>"));
  private static boolean isWordLike(final Token t) {
    return (t.kind == Kind.IDENT) || (t.kind == Kind.NUMBER) || (t.kind == Kind.STRING) || (t.kind == Kind.TEMPLATE)
        || (t.kind == Kind.REGEX);
  }

  private static boolean isOperandEnd(final Token t) {
    if (t == null) {
      return false;
    }
    switch (t.kind) {
      case NUMBER:
      case STRING:
      case TEMPLATE:
      case REGEX:
        return true;
      case IDENT:
        return !NON_ENDING_KEYWORDS.contains(t.text);
      case PUNCT:
        return t.text.equals(")") || t.text.equals("]") || t.text.equals("}") || t.text.equals("++")
            || t.text.equals("--");
      default:
        return false;
    }
  }

  /**
   * Whether {@code cur} grammatically continues the preceding expression,
   * so that a source line break before it carried no statement boundary.
   */
  private static boolean isContinuation(final Token cur) {
    if (cur.kind == Kind.TEMPLATE) {
      return true;
    }
    if (cur.kind == Kind.IDENT) {
      return cur.text.equals("in") || cur.text.equals("instanceof") || cur.text.equals("else")
          || cur.text.equals("catch") || cur.text.equals("finally") || cur.text.equals("while");
    }
    if (cur.kind != Kind.PUNCT) {
      return false;
    }
    final String s = cur.text;
    if (s.equals("++") || s.equals("--") || s.equals("!") || s.equals("~") || s.equals("{") || s.equals("...")) {
      return false;
    }
    if (s.equals(")") || s.equals("]") || s.equals("}") || s.equals(",") || s.equals(";") || s.equals(".")
        || s.equals("?.") || s.equals(":") || s.equals("?") || s.equals("(") || s.equals("[") || s.equals("=>")) {
      return true;
    }
    return BINARY_PUNCT.contains(s) || s.equals("+") || s.equals("-") || s.equals("*") || s.equals("/");
  }

  private static final class Brace {
    boolean objectType;
    boolean switchType;
    boolean doBlock;
    boolean caseActive;
    boolean labelActive;
    boolean sawAny;
    int parenAtOpen;
    int bracketAtOpen;
    int savedTernary;
  }

  private static final class Paren {
    String keyword = "";
    int braceAtOpen;
    int bracketAtOpen;
    int savedTernary;
  }

  private static final class Formatter {
    private final StringBuilder out = new StringBuilder();
    private final List<Brace> braces = new ArrayList<>();
    private final List<Paren> parens = new ArrayList<>();
    private final Deque<Integer> brackets = new ArrayDeque<>(); // saved ternary depths
    private int ternaryDepth;
    private Token prevSig;
    private Token prevPrevSig;
    private boolean prevWasBinary;
    private boolean afterLineComment;
    private boolean blockCommentNewline;
    private boolean forceNewlineNext;
    private boolean lastSemicolonForHeader;
    private boolean lastColonWasCase;
    private String closedParenKeyword;
    private boolean prevClosedBraceWasDo;
    private boolean atLineStart = true;

    String result() {
      return out.toString();
    }

    void emit(final Token token) {
      if ((token.kind == Kind.COMMENT_LINE) || (token.kind == Kind.COMMENT_BLOCK)) {
        emitComment(token);
        return;
      }
      final int effectiveNewlines = token.newlinesBefore + (blockCommentNewline ? 1 : 0);
      blockCommentNewline = false;
      final char sep = decide(token, effectiveNewlines);
      appendSeparator(sep, token, effectiveNewlines, false);
      forceNewlineNext = false;
      out.append(token.text);
      atLineStart = false;
      afterLineComment = false;
      if (!braces.isEmpty()) {
        braces.get(braces.size() - 1).sawAny = true;
      }
      updateState(token);
      prevPrevSig = prevSig;
      prevSig = token;
    }

    private void emitComment(final Token token) {
      final int effectiveNewlines = token.newlinesBefore + (blockCommentNewline ? 1 : 0);
      blockCommentNewline = false;
      char sep = 0;
      if (out.length() == 0) {
        sep = 0;
      } else if (afterLineComment || forceNewlineNext) {
        sep = '\n';
      } else if (atLineStart) {
        sep = 0;
      } else if ((prevSig != null) && (prevSig.isPunct("{") || prevSig.isPunct(";") || prevSig.isPunct("}"))) {
        sep = '\n';
      } else if ((effectiveNewlines > 0) && isOperandEnd(prevSig)) {
        sep = '\n';
      } else if (needsSpaceAfterPrev()) {
        sep = ' ';
      }
      appendSeparator(sep, token, effectiveNewlines, true);
      out.append(token.text);
      forceNewlineNext = false;
      lastColonWasCase = false;
      if (token.kind == Kind.COMMENT_LINE) {
        afterLineComment = true;
        blockCommentNewline = false;
      } else {
        blockCommentNewline = containsLineTerminator(token.text);
        afterLineComment = false;
      }
      atLineStart = blockCommentNewline && token.text.endsWith("\n");
    }

    private static boolean containsLineTerminator(final String s) {
      for (int i = 0; i < s.length(); i++) {
        if (isLineTerminator(s.charAt(i))) {
          return true;
        }
      }
      return false;
    }

    /** Whether a space is needed after the previous significant token. */
    private boolean needsSpaceAfterPrev() {
      if (prevSig == null) {
        return false;
      }
      if (isWordLike(prevSig)) {
        return true;
      }
      if (prevSig.kind != Kind.PUNCT) {
        return false;
      }
      final String p = prevSig.text;
      if (p.equals("?") || p.equals(":") || BINARY_PUNCT.contains(p)) {
        return true;
      }
      if (prevWasBinary && (p.equals("+") || p.equals("-") || p.equals("*") || p.equals("/"))) {
        return true;
      }
      return false;
    }

    private void appendSeparator(final char sep, final Token cur, final int effectiveNewlines, final boolean isComment) {
      if (sep == '\n') {
        out.append('\n');
        // Preserve a single blank line between statements, but not after
        // '{' or after a line comment.
        if (!isComment && !afterLineComment && !forceNewlineNext && (effectiveNewlines >= 2) && (prevSig != null)
            && (prevSig.isPunct(";") || prevSig.isPunct("}"))) {
          out.append('\n');
        }
        final int level = indentFor(cur);
        for (int i = 0; i < level; i++) {
          out.append("    ");
        }
        atLineStart = true;
      } else if (sep == ' ') {
        out.append(' ');
        atLineStart = false;
      }
    }

    private boolean isCaseLabelToken(final Token t) {
      return t.isIdent("case") || t.isIdent("default");
    }

    private int indentFor(final Token cur) {
      final boolean closing = cur.isPunct("}");
      int level = 0;
      for (int i = 0; i < braces.size(); i++) {
        final Brace b = braces.get(i);
        final boolean isTop = (i == braces.size() - 1);
        if (closing && isTop) {
          continue;
        }
        level++;
        if (b.switchType && b.caseActive) {
          if (isTop && isCaseLabelToken(cur) && isDirectlyIn(b)) {
            continue;
          }
          level++;
        }
      }
      return level;
    }

    /** Whether the next token is directly in this brace body (no extra paren/bracket opened inside it). */
    private boolean isDirectlyIn(final Brace b) {
      return (parens.size() == b.parenAtOpen) && (brackets.size() == b.bracketAtOpen);
    }

    private Brace topBrace() {
      return braces.isEmpty() ? null : braces.get(braces.size() - 1);
    }

    private boolean isObjectCommaContext() {
      final Brace b = topBrace();
      return (b != null) && b.objectType && (parens.size() == b.parenAtOpen) && (brackets.size() == b.bracketAtOpen);
    }

    private boolean isForHeaderSemicolon() {
      if (parens.isEmpty()) {
        return false;
      }
      final Paren p = parens.get(parens.size() - 1);
      return (braces.size() == p.braceAtOpen) && (brackets.size() == p.bracketAtOpen);
    }

    /** Binary role of {@code cur} given the token before it. */
    private boolean computeBinary(final Token cur, final Token before) {
      if (cur.kind != Kind.PUNCT) {
        return false;
      }
      if (BINARY_PUNCT.contains(cur.text)) {
        return true;
      }
      if ((cur.text.equals("+") || cur.text.equals("-") || cur.text.equals("*") || cur.text.equals("/"))
          && isOperandEnd(before)) {
        return true;
      }
      return false;
    }

    /** Whether concatenating the two tokens would re-lex differently. */
    private boolean wouldMerge(final Token a, final Token b) {
      if (a == null) {
        return false;
      }
      try {
        final Lexer mini = new Lexer(a.text + b.text);
        final Token first = mini.nextToken();
        if (first == null) {
          return false;
        }
        if (!first.text.equals(a.text)) {
          return true;
        }
        // '<' followed by '!' could form an HTML-like comment opener.
        return a.text.equals("<") && b.text.startsWith("!");
      } catch (final RuntimeException err) {
        return false;
      }
    }

    private boolean isLabelColon(final Token cur) {
      if (!cur.isPunct(":") || (prevSig == null) || (prevSig.kind != Kind.IDENT) || isOperandEnd(prevSig) == false) {
        return false;
      }
      if (NON_ENDING_KEYWORDS.contains(prevSig.text) || prevSig.text.equals("this") || prevSig.text.equals("super")) {
        return false;
      }
      if (prevPrevSig == null) {
        return true;
      }
      final String p = prevPrevSig.text;
      return p.equals("{") || p.equals("}") || p.equals(";") || p.equals(":") || p.equals(")");
    }

    private boolean isCaseColon(final Token cur) {
      if (!cur.isPunct(":")) {
        return false;
      }
      final Brace b = topBrace();
      return (b != null) && b.switchType && b.labelActive && (parens.size() == b.parenAtOpen)
          && (brackets.size() == b.bracketAtOpen);
    }

    private char decideColonSpace(final Token cur) {
      if (ternaryDepth > 0) {
        return ' ';
      }
      final Brace b = topBrace();
      if ((b != null) && b.objectType && (parens.size() == b.parenAtOpen) && (brackets.size() == b.bracketAtOpen)) {
        return 0;
      }
      if (isCaseColon(cur) || isLabelColon(cur)) {
        return 0;
      }
      return ' ';
    }

    private boolean isObjectBraceStart() {
      if (prevSig == null) {
        return false;
      }
      if (prevSig.kind == Kind.IDENT) {
        final String s = prevSig.text;
        return s.equals("return") || s.equals("throw") || s.equals("case") || s.equals("typeof") || s.equals("void")
            || s.equals("delete") || s.equals("await") || s.equals("yield") || s.equals("in")
            || s.equals("instanceof");
      }
      if (prevSig.kind != Kind.PUNCT) {
        return false;
      }
      final String p = prevSig.text;
      if (p.equals("=>") || p.equals(")") || p.equals("{") || p.equals("}") || p.equals(";") || p.equals("]")
          || p.equals(".")) {
        return false;
      }
      if (p.equals(":") && lastColonWasCase) {
        return false;
      }
      // '(', '[', ',', '?' and all operators/expressions introduce an object.
      return !p.equals("?.");
    }

    /**
     * Chooses the separator before {@code cur}: newline, space or none.
     * The order matters: restricted productions ({@code return} etc.) and
     * ASI-sensitive line-break preservation must win over cosmetic rules.
     */
    private char decide(final Token cur, final int effectiveNewlines) {
      if (out.length() == 0) {
        return 0;
      }
      if (afterLineComment) {
        return '\n';
      }
      if (forceNewlineNext) {
        return '\n';
      }
      if (cur.isPunct("}")) {
        final Brace b = topBrace();
        if ((b != null) && !b.sawAny) {
          return 0; // empty {} stays inline
        }
        return '\n';
      }
      if ((prevSig != null) && prevSig.isPunct("{")) {
        return '\n';
      }
      if (cur.isPunct(";") || cur.isPunct(",") || cur.isPunct(")") || cur.isPunct("]")) {
        return 0;
      }
      if ((prevSig != null) && (prevSig.kind == Kind.IDENT) && RESTRICTED_KEYWORDS.contains(prevSig.text)) {
        // No line break may be introduced (or removed) here: 'throw' with a
        // following line break is a syntax error, and 'return\nx' differs
        // from 'return x'. A source line break is therefore preserved.
        if (prevSig.isIdent("yield") && cur.isPunct("*") && (effectiveNewlines == 0)) {
          return 0;
        }
        return (effectiveNewlines > 0) ? '\n' : ' ';
      }
      if ((prevSig != null) && prevSig.isPunct(";")) {
        return lastSemicolonForHeader ? ' ' : '\n';
      }
      if ((prevSig != null) && prevSig.isPunct(",")) {
        return isObjectCommaContext() ? '\n' : ' ';
      }
      // Preserve a source line break that separated two statements relying
      // on automatic semicolon insertion (including before prefix ++/--).
      if ((effectiveNewlines > 0) && isOperandEnd(prevSig) && !isContinuation(cur)) {
        return '\n';
      }
      if ((prevSig != null) && prevSig.isPunct("}")) {
        // After a closing brace start a new line, unless the current token
        // grammatically continues the preceding expression/statement tail.
        if (cur.isPunct(";") || cur.isPunct(",") || cur.isPunct(")") || cur.isPunct("]") || cur.isPunct(".")
            || cur.isPunct("?.") || cur.isPunct(":") || cur.isPunct("?") || cur.isPunct("=>") || cur.isPunct("(")
            || cur.isPunct("[") || (cur.kind == Kind.TEMPLATE) || (cur.kind == Kind.PUNCT && computeBinary(cur, prevSig))
            || cur.isIdent("in") || cur.isIdent("instanceof")) {
          // fall through to the token-based rules below
        } else if (cur.isIdent("else") || cur.isIdent("catch") || cur.isIdent("finally")
            || (cur.isIdent("while") && prevClosedBraceWasDo)) {
          return ' ';
        } else {
          return '\n';
        }
      }

      char sep = decideByToken(cur);
      if ((sep == 0) && wouldMerge(prevSig, cur)) {
        sep = ' ';
      }
      return sep;
    }

    private char decideByToken(final Token cur) {
      // Closing / separating punctuation never takes a leading space.
      if (cur.isPunct(")") || cur.isPunct("]") || cur.isPunct(",") || cur.isPunct(";") || cur.isPunct(".")
          || cur.isPunct("?.")) {
        return 0;
      }
      if ((prevSig != null) && (prevSig.isPunct(".") || prevSig.isPunct("?."))) {
        return 0;
      }
      // Brace-less body of a control-flow header: 'if (x) y();'.
      if ((prevSig != null) && prevSig.isPunct(")") && (closedParenKeyword != null)
          && CONTROL_PAREN_KEYWORDS.contains(closedParenKeyword)) {
        return ' ';
      }
      if (cur.isPunct(":")) {
        return decideColonSpace(cur);
      }
      if (cur.isPunct("{")) {
        if ((prevSig != null) && (prevSig.isPunct("(") || prevSig.isPunct("["))) {
          return 0;
        }
        if ((prevSig != null) && (prevSig.isPunct(")") || prevSig.isPunct("]"))) {
          return ' ';
        }
        if ((prevSig != null) && prevSig.kind == Kind.PUNCT && !prevWasBinary
            && !prevSig.text.equals("?") && !prevSig.text.equals(":")) {
          return 0; // after a unary operator
        }
        return ' ';
      }
      if (cur.isPunct("(")) {
        if ((prevSig != null) && (prevSig.kind == Kind.IDENT)) {
          if (SPACE_BEFORE_PAREN_KEYWORDS.contains(prevSig.text)) {
            return ' ';
          }
          return isOperandEnd(prevSig) ? 0 : ' ';
        }
        if (isOperandEnd(prevSig)) {
          return 0;
        }
        return needsSpaceAfterPrev() ? ' ' : 0;
      }
      if (cur.isPunct("[")) {
        if ((prevSig != null) && (prevSig.kind == Kind.IDENT) && !isOperandEnd(prevSig)) {
          return ' ';
        }
        if (isOperandEnd(prevSig)) {
          return 0;
        }
        return needsSpaceAfterPrev() ? ' ' : 0;
      }
      if (cur.kind == Kind.TEMPLATE) {
        // Tagged template: no space after its tag.
        if (isOperandEnd(prevSig) && (prevSig.kind == Kind.IDENT) && !NON_ENDING_KEYWORDS.contains(prevSig.text)) {
          return 0;
        }
        if (isOperandEnd(prevSig) && (prevSig.kind != Kind.IDENT)) {
          return 0;
        }
        return needsSpaceAfterPrev() ? ' ' : 0;
      }
      if (cur.kind == Kind.PUNCT) {
        final String s = cur.text;
        if (s.equals("++") || s.equals("--")) {
          if (isOperandEnd(prevSig)) {
            return 0; // postfix (the newline case was handled in decide())
          }
          return needsSpaceAfterPrev() ? ' ' : 0;
        }
        if (s.equals("*") && (prevSig != null) && prevSig.isIdent("function")) {
          return 0;
        }
        if (computeBinary(cur, prevSig)) {
          return ' ';
        }
        // Unary operators (! ~ + - and prefix ++/-- above).
        return needsSpaceAfterPrev() ? ' ' : 0;
      }
      // Word-like token (identifier, number, string, regex).
      if ((prevSig != null) && (prevSig.kind == Kind.PUNCT) && prevSig.isPunct("...")) {
        return 0;
      }
      if (needsSpaceAfterPrev()) {
        return ' ';
      }
      if ((prevSig != null) && isWordLike(prevSig)) {
        return ' ';
      }
      return 0;
    }

    private void updateState(final Token token) {
      final Token before = prevSig;
      final boolean wasBinary = computeBinary(token, before);
      lastColonWasCase = false;
      final String closedParen = closedParenKeyword;
      closedParenKeyword = null;
      prevClosedBraceWasDo = false;

      if (token.kind == Kind.IDENT && (token.isIdent("case") || token.isIdent("default"))) {
        final Brace b = topBrace();
        if ((b != null) && b.switchType && (parens.size() == b.parenAtOpen) && (brackets.size() == b.bracketAtOpen)) {
          b.labelActive = true;
        }
      }

      if (token.isPunct("{")) {
        final Brace b = new Brace();
        b.objectType = isObjectBraceStart();
        b.switchType = "switch".equals(closedParen);
        b.doBlock = (before != null) && before.isIdent("do");
        b.parenAtOpen = parens.size();
        b.bracketAtOpen = brackets.size();
        b.savedTernary = ternaryDepth;
        braces.add(b);
        ternaryDepth = 0;
      } else if (token.isPunct("}")) {
        if (!braces.isEmpty()) {
          final Brace b = braces.remove(braces.size() - 1);
          ternaryDepth = b.savedTernary;
          prevClosedBraceWasDo = b.doBlock;
        }
      } else if (token.isPunct("(")) {
        final Paren p = new Paren();
        p.keyword = ((before != null) && (before.kind == Kind.IDENT)) ? before.text : "";
        p.braceAtOpen = braces.size();
        p.bracketAtOpen = brackets.size();
        p.savedTernary = ternaryDepth;
        parens.add(p);
        ternaryDepth = 0;
      } else if (token.isPunct(")")) {
        if (!parens.isEmpty()) {
          final Paren p = parens.remove(parens.size() - 1);
          ternaryDepth = p.savedTernary;
          closedParenKeyword = p.keyword;
        }
      } else if (token.isPunct("[")) {
        brackets.push(Integer.valueOf(ternaryDepth));
        ternaryDepth = 0;
      } else if (token.isPunct("]")) {
        if (!brackets.isEmpty()) {
          ternaryDepth = brackets.pop().intValue();
        }
      } else if (token.isPunct("?")) {
        ternaryDepth++;
      } else if (token.isPunct(":")) {
        if (ternaryDepth > 0) {
          ternaryDepth--;
        } else if (isCaseColon(token)) {
          final Brace b = topBrace();
          b.labelActive = false;
          b.caseActive = true;
          forceNewlineNext = true;
          lastColonWasCase = true;
        }
      } else if (token.isPunct(";")) {
        lastSemicolonForHeader = isForHeaderSemicolon();
      }
      // Tokens other than ':' clear the case-colon flag (set above only
      // for a case colon); comments clear it in emitComment().
      if (!token.isPunct(":")) {
        lastColonWasCase = false;
      }
      prevWasBinary = wasBinary;
    }
  }
}
