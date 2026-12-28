package org.lobobrowser.html.domimpl;

import java.util.ArrayList;

import org.eclipse.jdt.annotation.NonNull;
import org.lobobrowser.html.style.ComputedJStyleProperties;
import org.lobobrowser.html.style.JStyleProperties;
import org.lobobrowser.js.HideFromJS;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import cz.vutbr.web.css.CSSProperty;
import cz.vutbr.web.css.NodeData;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.css.TermFunction;
import cz.vutbr.web.css.TermIdent;
import cz.vutbr.web.css.TermList;
import cz.vutbr.web.css.TermString;
import cz.vutbr.web.css.TermURI;

// TODO: Extend a common interface or a minimal class instead of HTMLElementImpl
public class GeneratedElement extends HTMLElementImpl {

  private static final String[] DEFAULT_QUOTES = new String[] { "\"", "\"", "'", "'" };

  private final NodeData nodeData;
  private JStyleProperties currentStyle;
  private final @NonNull TermList content;
  private NodeImpl[] cachedChildren;

  public GeneratedElement(final HTMLElementImpl parent, final NodeData nodeData, final @NonNull TermList content) {
    super("");
    setParentImpl(parent);
    setOwnerDocument(parent.getOwnerDocument());
    this.nodeData = nodeData;
    this.content = content;
  }

  @Override
  @HideFromJS
  public @NonNull JStyleProperties getCurrentStyle() {
    synchronized (this) {
      if (currentStyle != null) {
        return currentStyle;
      }
      currentStyle = new ComputedJStyleProperties(this, nodeData, true);
      return currentStyle;
    }
  }

  @Override
  @HideFromJS
  public NodeData getResolvedNodeData() {
    return this.nodeData;
  }

  @Override
  @HideFromJS
  public boolean hasFirstLetterRules() {
    return false;
  }

  @Override
  @HideFromJS
  public NodeData computeRawFirstLetterNodeData() {
    return null;
  }

  @Override
  public NodeImpl[] getChildrenArray() {
    synchronized (this) {
      if (this.cachedChildren != null) {
        return this.cachedChildren;
      }
      final var nodeList = new ArrayList<NodeImpl>();
      final int baseDepth = computeBaseQuoteDepth();
      int localDepth = 0;
      for (final var c : content) {
        if (c instanceof TermIdent) {
          final String ident = ((TermIdent) c).getValue();
          if ("open-quote".equalsIgnoreCase(ident)) {
            final String q = resolveQuote(true, baseDepth + localDepth);
            localDepth++;
            appendTextChild(nodeList, q);
          } else if ("no-open-quote".equalsIgnoreCase(ident)) {
            localDepth++;
          } else if ("close-quote".equalsIgnoreCase(ident)) {
            localDepth--;
            final String q = resolveQuote(false, Math.max(0, baseDepth + localDepth));
            appendTextChild(nodeList, q);
          } else if ("no-close-quote".equalsIgnoreCase(ident)) {
            localDepth--;
          }
        } else if (c instanceof TermString) {
          appendTextChild(nodeList, ((TermString) c).getValue());
        } else if (c instanceof TermURI) {
          // TODO
        } else if (c instanceof TermFunction) {
          final TermFunction f = (TermFunction) c;
          if (f.getFunctionName().equals("attr")) {
            final var params = f.getValue();
            if (params.size() > 0) {
              final String val = ((ElementImpl) getParentNode()).getAttribute(params.get(0).toString());
              appendTextChild(nodeList, val);
            }
          } else {
            // TODO
          }
        }
      }
      final NodeImpl[] result = nodeList.toArray(new NodeImpl[nodeList.size()]);
      this.cachedChildren = result;
      return result;
    }
  }

  private void appendTextChild(final ArrayList<NodeImpl> nodeList, final String value) {
    if (value == null) {
      return;
    }
    final Text txt = getOwnerDocument().createTextNode(value);
    final NodeImpl textNode = (NodeImpl) txt;
    textNode.setParentImpl(this);
    nodeList.add(textNode);
  }

  private int computeQuoteDelta() {
    int delta = 0;
    for (final Term<?> c : this.content) {
      if (c instanceof TermIdent) {
        final String ident = ((TermIdent) c).getValue();
        if ("open-quote".equalsIgnoreCase(ident) || "no-open-quote".equalsIgnoreCase(ident)) {
          delta++;
        } else if ("close-quote".equalsIgnoreCase(ident) || "no-close-quote".equalsIgnoreCase(ident)) {
          delta--;
        }
      }
    }
    return delta;
  }

  private int computeBaseQuoteDepth() {
    int depth = 0;
    final Node parent = getParentNode();
    if (!(parent instanceof HTMLElementImpl)) {
      return 0;
    }
    final HTMLElementImpl owner = (HTMLElementImpl) parent;
    final NodeImpl ownerBefore = owner.getBeforeNode();
    if ((this == owner.getAfterNode()) && (ownerBefore instanceof GeneratedElement)) {
      depth += ((GeneratedElement) ownerBefore).computeQuoteDelta();
    }
    Node cur = owner.getParentNode();
    while (cur instanceof HTMLElementImpl) {
      final HTMLElementImpl anc = (HTMLElementImpl) cur;
      final NodeImpl ancBefore = anc.getBeforeNode();
      if (ancBefore instanceof GeneratedElement) {
        depth += ((GeneratedElement) ancBefore).computeQuoteDelta();
      }
      cur = anc.getParentNode();
    }
    return Math.max(0, depth);
  }

  private String resolveQuote(final boolean isOpen, final int depth) {
    final CSSProperty.Quotes qProp = this.nodeData.getProperty("quotes", true);
    if (qProp == CSSProperty.Quotes.NONE) {
      return null;
    }
    final TermList qList = this.nodeData.getValue(TermList.class, "quotes", true);
    if (qList != null && qList.size() >= 2) {
      final ArrayList<String> strings = new ArrayList<>(qList.size());
      for (final Term<?> t : qList) {
        if (t instanceof TermString) {
          strings.add(((TermString) t).getValue());
        }
      }
      final int numPairs = strings.size() / 2;
      if (numPairs > 0) {
        final int pairIndex = Math.min(Math.max(0, depth), numPairs - 1);
        return strings.get(pairIndex * 2 + (isOpen ? 0 : 1));
      }
    }
    final int numPairs = DEFAULT_QUOTES.length / 2;
    final int pairIndex = Math.min(Math.max(0, depth), numPairs - 1);
    return DEFAULT_QUOTES[pairIndex * 2 + (isOpen ? 0 : 1)];
  }
}
