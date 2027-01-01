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
 * Created on Oct 8, 2005
 */
package org.lobobrowser.html.domimpl;

import java.util.Locale;
import java.util.Map;

import org.w3c.dom.DOMException;
import org.w3c.dom.html.HTMLElement;

class ElementFactory {
  private final Map<String, HTMLElementBuilder> builders;

  private ElementFactory() {
    // This sets up builders for each known element tag.
    final HTMLElementBuilder div = new HTMLElementBuilder.Div();
    final HTMLElementBuilder qb = new HTMLElementBuilder.Quote();
    final HTMLElementBuilder heading = new HTMLElementBuilder.Heading();
    this.builders = Map.ofEntries(
        Map.entry("HTML", new HTMLElementBuilder.Html()),
        Map.entry("TITLE", new HTMLElementBuilder.Title()),
        Map.entry("BASE", new HTMLElementBuilder.Base()),
        Map.entry("DIV", div),
        Map.entry("DL", div),
        Map.entry("BODY", new HTMLElementBuilder.Body()),
        Map.entry("PRE", new HTMLElementBuilder.Pre()),
        Map.entry("P", new HTMLElementBuilder.P()),
        Map.entry("BLOCKQUOTE", qb),
        Map.entry("Q", qb),
        Map.entry("SPAN", new HTMLElementBuilder.Span()),
        Map.entry("SCRIPT", new HTMLElementBuilder.Script()),
        Map.entry("IMG", new HTMLElementBuilder.Img()),
        Map.entry("STYLE", new HTMLElementBuilder.Style()),
        Map.entry("LINK", new HTMLElementBuilder.Link()),
        Map.entry("A", new HTMLElementBuilder.Anchor()),
        Map.entry("ANCHOR", new HTMLElementBuilder.Anchor()),
        Map.entry("TABLE", new HTMLElementBuilder.Table()),
        Map.entry("TD", new HTMLElementBuilder.Td()),
        Map.entry("TH", new HTMLElementBuilder.Th()),
        Map.entry("TR", new HTMLElementBuilder.Tr()),
        Map.entry("FORM", new HTMLElementBuilder.Form()),
        Map.entry("INPUT", new HTMLElementBuilder.Input()),
        Map.entry("BUTTON", new HTMLElementBuilder.Button()),
        Map.entry("TEXTAREA", new HTMLElementBuilder.Textarea()),
        Map.entry("SELECT", new HTMLElementBuilder.Select()),
        Map.entry("OPTION", new HTMLElementBuilder.Option()),
        Map.entry("FRAMESET", new HTMLElementBuilder.Frameset()),
        Map.entry("FRAME", new HTMLElementBuilder.Frame()),
        Map.entry("IFRAME", new HTMLElementBuilder.IFrame()),
        Map.entry("UL", new HTMLElementBuilder.Ul()),
        Map.entry("OL", new HTMLElementBuilder.Ol()),
        Map.entry("LI", new HTMLElementBuilder.Li()),
        Map.entry("HR", new HTMLElementBuilder.Hr()),
        Map.entry("BR", new HTMLElementBuilder.Br()),
        Map.entry("OBJECT", new HTMLElementBuilder.HtmlObject()),
        Map.entry("APPLET", new HTMLElementBuilder.Applet()),
        Map.entry("EMBED", new HTMLElementBuilder.NonStandard()),
        Map.entry("FONT", new HTMLElementBuilder.Font()),
        Map.entry("BASEFONT", new HTMLElementBuilder.BaseFont()),
        Map.entry("H1", heading),
        Map.entry("H2", heading),
        Map.entry("H3", heading),
        Map.entry("H4", heading),
        Map.entry("H5", heading),
        Map.entry("H6", heading),
        Map.entry("CANVAS", new HTMLElementBuilder.Canvas()),
        Map.entry("SVG", new HTMLElementBuilder.Svg()));
  }

  private static ElementFactory instance = new ElementFactory();

  public static ElementFactory getInstance() {
    return instance;
  }

  public final HTMLElement createElement(final HTMLDocumentImpl document, final String name) throws DOMException {
    final String normalName = name.toUpperCase(Locale.ENGLISH);
    // No need to synchronize; read-only map at this point.
    final HTMLElementBuilder builder = this.builders.get(normalName);
    if (builder == null) {
      // TODO: IE would assume name is html text here?
      // TODO: ^^ Other browsers throw an exception if there are illegal characters in the name.
      //          But am not sure what the legal character set is. Characters like angle-brackets
      //          do throw an exception in Chromium and Firefox. - hrj
      final HTMLElementImpl element = new HTMLElementImpl(name);
      element.setOwnerDocument(document);
      return element;
    } else {
      return builder.create(document, name);
    }
  }
}
