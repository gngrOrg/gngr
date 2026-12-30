/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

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
 */
package org.lobobrowser.html.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Insets;
import java.awt.event.MouseEvent;
import java.io.StringReader;
import java.net.URL;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.jupiter.api.Test;
import org.lobobrowser.html.AbstractHtmlRendererContext;
import org.lobobrowser.html.BrowserFrame;
import org.lobobrowser.html.FormInput;
import org.lobobrowser.html.HtmlRendererContext;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.test.FakeUserAgentContext;
import org.lobobrowser.ua.UserAgentContext;
import org.w3c.dom.Document;
import org.w3c.dom.html.HTMLElement;

class FrameSetPanelTest {

  private static final class StubBrowserFrame implements BrowserFrame {
    private final Component component = new JPanel();
    private final HtmlRendererContext rcontext;
    private Document contentDocument;

    StubBrowserFrame(final HtmlRendererContext rcontext) {
      this.rcontext = rcontext;
    }

    @Override
    public Component getComponent() {
      return this.component;
    }

    @Override
    public void loadURL(final @NonNull URL url) {
    }

    @Override
    public Document getContentDocument() {
      return this.contentDocument;
    }

    @Override
    public void setContentDocument(final Document d) {
      this.contentDocument = d;
    }

    @Override
    public HtmlRendererContext getHtmlRendererContext() {
      return this.rcontext;
    }

    @Override
    public void setDefaultMarginInsets(final Insets insets) {
    }

    @Override
    public void setDefaultOverflowX(final int overflowX) {
    }

    @Override
    public void setDefaultOverflowY(final int overflowY) {
    }
  }

  private static final class StubRendererContext extends AbstractHtmlRendererContext {
    private final UserAgentContext uac;

    StubRendererContext(final UserAgentContext uac) {
      this.uac = uac;
    }

    @Override
    public UserAgentContext getUserAgentContext() {
      return this.uac;
    }

    @Override
    public BrowserFrame createBrowserFrame() {
      return new StubBrowserFrame(this);
    }

    @Override
    public void linkClicked(final HTMLElement linkNode, final @NonNull URL url, final String target) {
    }

    @Override
    public void navigate(final @NonNull URL url, final String target) {
    }

    @Override
    public void submitForm(final String method, final @NonNull URL action, final String target,
        final String enctype, final FormInput[] formInputs) {
    }

    @Override
    public void setCursor(final Optional<Cursor> cursorOpt) {
    }

    @Override
    public void jobsFinished() {
    }

    @Override
    public void setJobFinishedHandler(final Runnable runnable) {
    }

    @Override
    public boolean onMiddleClick(final HTMLElement element, final MouseEvent event) {
      return true;
    }
  }

  private static FrameSetPanel layoutFrameSet(final String html, final int width, final int height,
      final Insets borderInsets) throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext();
    final StubRendererContext rcontext = new StubRendererContext(uac);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac, rcontext);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/frameset.html"));
    final HTMLElementImpl frameset = (HTMLElementImpl) doc.getElementById("fs");
    assertNotNull(frameset, "Expected frameset element with id=fs");

    final AtomicReference<FrameSetPanel> panelRef = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> {
      final FrameSetPanel panel = new FrameSetPanel();
      panel.setBorder(BorderFactory.createEmptyBorder(
          borderInsets.top, borderInsets.left, borderInsets.bottom, borderInsets.right));
      panel.setSize(width, height);
      panel.setRootNode(frameset);
      panel.doLayout();
      panelRef.set(panel);
    });
    return panelRef.get();
  }

  @Test
  void verticalPercentageRowsSubtractTopAndBottomInsetsFromHeight() throws Exception {
    final String html = "<html><frameset id=\"fs\" rows=\"50%,50%\"><frame><frame></frameset></html>";
    final FrameSetPanel panel = layoutFrameSet(html, 400, 300, new Insets(30, 5, 50, 5));

    assertEquals(1, panel.getComponentCount());
    final JSplitPane sp = assertInstanceOf(JSplitPane.class, panel.getComponent(0));
    assertEquals(JSplitPane.VERTICAL_SPLIT, sp.getOrientation());
    assertEquals(110, sp.getDividerLocation());
  }

  @Test
  void verticalStarRowsSubtractTopAndBottomInsetsFromHeight() throws Exception {
    final String html = "<html><frameset id=\"fs\" rows=\"*,*\"><frame><frame></frameset></html>";
    final FrameSetPanel panel = layoutFrameSet(html, 400, 300, new Insets(40, 0, 60, 0));

    assertEquals(1, panel.getComponentCount());
    final JSplitPane sp = assertInstanceOf(JSplitPane.class, panel.getComponent(0));
    assertEquals(JSplitPane.VERTICAL_SPLIT, sp.getOrientation());
    assertEquals(100, sp.getDividerLocation());
  }

  @Test
  void gridFrameSetSubtractsHorizontalInsetsFromWidthAndVerticalInsetsFromHeight() throws Exception {
    final String html = "<html><frameset id=\"fs\" cols=\"50%,50%\" rows=\"50%,50%\">"
        + "<frame><frame><frame><frame></frameset></html>";
    final FrameSetPanel panel = layoutFrameSet(html, 400, 300, new Insets(20, 40, 20, 60));

    assertEquals(1, panel.getComponentCount());
    final JSplitPane outer = assertInstanceOf(JSplitPane.class, panel.getComponent(0));
    assertEquals(JSplitPane.HORIZONTAL_SPLIT, outer.getOrientation());
    assertEquals(150, outer.getDividerLocation());

    final JSplitPane left = assertInstanceOf(JSplitPane.class, outer.getLeftComponent());
    final JSplitPane right = assertInstanceOf(JSplitPane.class, outer.getRightComponent());
    assertEquals(JSplitPane.VERTICAL_SPLIT, left.getOrientation());
    assertEquals(130, left.getDividerLocation());
    assertEquals(JSplitPane.VERTICAL_SPLIT, right.getOrientation());
    assertEquals(130, right.getDividerLocation());
  }
}
