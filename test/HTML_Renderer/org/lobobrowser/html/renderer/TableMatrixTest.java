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
package org.lobobrowser.html.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;

import org.junit.jupiter.api.Test;
import org.lobobrowser.html.domimpl.HTMLDocumentImpl;
import org.lobobrowser.html.domimpl.HTMLElementImpl;
import org.lobobrowser.html.domimpl.NodeImpl;
import org.lobobrowser.html.parser.DocumentBuilderImpl;
import org.lobobrowser.html.parser.InputSourceImpl;
import org.lobobrowser.html.renderer.TableMatrix.RTableRowGroup;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.test.FakeUserAgentContext;

class TableMatrixTest {

  private static final class StubRenderableContainer implements RenderableContainer {
    private final int width;
    private final int height;
    private Collection<DelayedPair> delayedPairs;

    StubRenderableContainer(final int width, final int height) {
      this.width = width;
      this.height = height;
    }

    @Override
    public Component addComponent(final Component component) {
      return component;
    }

    @Override
    public void invalidateLayoutUpTree() {
    }

    @Override
    public void repaint(final int x, final int y, final int width, final int height) {
    }

    @Override
    public void relayout() {
    }

    @Override
    public void updateAllWidgetBounds() {
    }

    @Override
    public Color getPaintedBackgroundColor() {
      return null;
    }

    @Override
    public Point getGUIPoint(final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public void focus() {
    }

    @Override
    public void addDelayedPair(final DelayedPair pair) {
      if (this.delayedPairs == null) {
        this.delayedPairs = new ArrayList<>();
      }
      this.delayedPairs.add(pair);
    }

    @Override
    public Collection<DelayedPair> getDelayedPairs() {
      return this.delayedPairs;
    }

    @Override
    public RenderableContainer getParentContainer() {
      return null;
    }

    @Override
    public void clearDelayedPairs() {
      if (this.delayedPairs != null) {
        this.delayedPairs.clear();
      }
    }

    @Override
    public int getHeight() {
      return this.height;
    }

    @Override
    public int getWidth() {
      return this.width;
    }

    @Override
    public int getX() {
      return 0;
    }

    @Override
    public int getY() {
      return 0;
    }

    @Override
    public Insets getInsets(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Insets getInsetsMarginBorder(final boolean hscroll, final boolean vscroll) {
      return RBlockViewport.ZERO_INSETS;
    }

    @Override
    public Rectangle getVisualBounds() {
      return new Rectangle(0, 0, this.width, this.height);
    }

    @Override
    public int getVisualWidth() {
      return this.width;
    }

    @Override
    public int getVisualHeight() {
      return this.height;
    }

    @Override
    public Point translateDescendentPoint(final BoundableRenderable descendent, final int x, final int y) {
      return new Point(x, y);
    }

    @Override
    public Point getOriginRelativeTo(final RCollection bodyLayout) {
      return new Point(0, 0);
    }

    @Override
    public Point getOriginRelativeToAbs(final RCollection bodyLayout) {
      return new Point(0, 0);
    }
  }

  private static final FrameContext STUB_FRAME_CONTEXT = new FrameContext() {
    @Override
    public void resetSelection(final RenderableSpot rpoint) {
    }

    @Override
    public void expandSelection(final RenderableSpot rpoint) {
    }

    @Override
    public void delayedRelayout(final NodeImpl node) {
    }
  };

  private static int px(final int cssPx) {
    return HtmlValues.getPixelSize(cssPx + "px", null, 0);
  }

  private static HTMLDocumentImpl layoutHtml(final String html, final int viewportW, final int viewportH)
      throws Exception {
    final FakeUserAgentContext uac = new FakeUserAgentContext().withInternalCSSEnabled(true);
    final DocumentBuilderImpl builder = new DocumentBuilderImpl(uac);
    final HTMLDocumentImpl doc = (HTMLDocumentImpl) builder.parse(
        new InputSourceImpl(new StringReader(html), "http://example.test/table-matrix.html"));
    final RBlock root = new RBlock(doc, 0, uac, null, STUB_FRAME_CONTEXT,
        new StubRenderableContainer(viewportW, viewportH));
    root.layout(viewportW, viewportH, true, true, null, false);
    return doc;
  }

  private static RTableRowGroup findRowGroup(final RTable table, final HTMLElementImpl rowGroupElem) {
    final Iterator<? extends Renderable> it = table.getRenderables(false);
    while (it.hasNext()) {
      final Renderable r = it.next();
      if (r instanceof RTableRowGroup rg && rg.getModelNode() == rowGroupElem) {
        return rg;
      }
    }
    return null;
  }

  private static RTableCell findCell(final HTMLDocumentImpl doc, final String id) {
    final HTMLElementImpl elem = (HTMLElementImpl) doc.getElementById(id);
    assertNotNull(elem, "Expected element with id=" + id);
    return assertInstanceOf(RTableCell.class, elem.getUINode());
  }

  @Test
  void rowGroupRightBorderOverridesThinnerRightmostCellDespiteThickLeftmostCell() throws Exception {
    final String html = "<html><body>"
        + "<table id=\"t\">"
        + "<tbody id=\"tb\" style=\"border-right: 8px solid red;\">"
        + "<tr>"
        + "<td id=\"c1\" style=\"border-right: 16px solid blue;\">L</td>"
        + "<td id=\"c2\" style=\"border-right: 4px solid green;\">R</td>"
        + "</tr>"
        + "</tbody>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb"));
    assertNotNull(rGroup);
    final RTableCell c1 = findCell(doc, "c1");
    final RTableCell c2 = findCell(doc, "c2");

    assertFalse(rGroup.borderOverrider.rightOverridden);
    assertEquals(px(8), rGroup.getBorderInsets().right);

    assertTrue(c2.borderOverrider.rightOverridden);
    assertEquals(0, c2.getBorderInsets().right);

    assertFalse(c1.borderOverrider.rightOverridden);
    assertEquals(px(16), c1.getBorderInsets().right);
  }

  @Test
  void thickerRightmostCellOverridesRowGroupRightBorderDespiteThinLeftmostCell() throws Exception {
    final String html = "<html><body>"
        + "<table id=\"t\">"
        + "<tbody id=\"tb\" style=\"border-right: 8px solid red;\">"
        + "<tr>"
        + "<td id=\"c1\" style=\"border-right: 0px solid blue;\">L</td>"
        + "<td id=\"c2\" style=\"border-right: 16px solid green;\">R</td>"
        + "</tr>"
        + "</tbody>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb"));
    assertNotNull(rGroup);
    final RTableCell c1 = findCell(doc, "c1");
    final RTableCell c2 = findCell(doc, "c2");

    assertTrue(rGroup.borderOverrider.rightOverridden);
    assertEquals(0, rGroup.getBorderInsets().right);

    assertFalse(c2.borderOverrider.rightOverridden);
    assertEquals(px(16), c2.getBorderInsets().right);

    assertFalse(c1.borderOverrider.rightOverridden);
    assertEquals(0, c1.getBorderInsets().right);
  }

  @Test
  void multiRowGroupUsesMinimumRightmostCellBorderAcrossRows() throws Exception {
    final String html = "<html><body>"
        + "<table id=\"t\">"
        + "<tbody id=\"tb\" style=\"border-right: 8px solid red;\">"
        + "<tr>"
        + "<td id=\"r1c1\" style=\"border-right: 16px solid blue;\">R1L</td>"
        + "<td id=\"r1c2\" style=\"border-right: 16px solid green;\">R1R</td>"
        + "</tr>"
        + "<tr>"
        + "<td id=\"r2c1\" style=\"border-right: 16px solid blue;\">R2L</td>"
        + "<td id=\"r2c2\" style=\"border-right: 4px solid green;\">R2R</td>"
        + "</tr>"
        + "</tbody>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb"));
    assertNotNull(rGroup);
    final RTableCell r1c1 = findCell(doc, "r1c1");
    final RTableCell r1c2 = findCell(doc, "r1c2");
    final RTableCell r2c1 = findCell(doc, "r2c1");
    final RTableCell r2c2 = findCell(doc, "r2c2");

    assertFalse(rGroup.borderOverrider.rightOverridden);
    assertEquals(px(8), rGroup.getBorderInsets().right);

    assertTrue(r1c2.borderOverrider.rightOverridden);
    assertEquals(0, r1c2.getBorderInsets().right);

    assertTrue(r2c2.borderOverrider.rightOverridden);
    assertEquals(0, r2c2.getBorderInsets().right);

    assertFalse(r1c1.borderOverrider.rightOverridden);
    assertEquals(px(16), r1c1.getBorderInsets().right);

    assertFalse(r2c1.borderOverrider.rightOverridden);
    assertEquals(px(16), r2c1.getBorderInsets().right);
  }

  @Test
  void rowGroupBottomBorderOverridesThinnerLastRowDespiteThickFirstRow() throws Exception {
    final String html = "<html><body>"
        + "<table id=\"t\">"
        + "<tbody id=\"tb\" style=\"border-bottom: 8px solid red;\">"
        + "<tr><td id=\"r1c1\" style=\"border-bottom: 16px solid blue;\">R1</td></tr>"
        + "<tr><td id=\"r2c1\" style=\"border-bottom: 4px solid green;\">R2</td></tr>"
        + "</tbody>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb"));
    assertNotNull(rGroup);
    final RTableCell r1c1 = findCell(doc, "r1c1");
    final RTableCell r2c1 = findCell(doc, "r2c1");

    assertFalse(rGroup.borderOverrider.bottomOverridden);
    assertEquals(px(8), rGroup.getBorderInsets().bottom);

    assertTrue(r2c1.borderOverrider.bottomOverridden);
    assertEquals(0, r2c1.getBorderInsets().bottom);

    assertFalse(r1c1.borderOverrider.bottomOverridden);
    assertEquals(px(16), r1c1.getBorderInsets().bottom);
  }

  @Test
  void thickerLastRowOverridesRowGroupBottomBorderDespiteThinFirstRow() throws Exception {
    final String html = "<html><body>"
        + "<table id=\"t\">"
        + "<tbody id=\"tb\" style=\"border-bottom: 8px solid red;\">"
        + "<tr><td id=\"r1c1\" style=\"border-bottom: 4px solid blue;\">R1</td></tr>"
        + "<tr><td id=\"r2c1\" style=\"border-bottom: 16px solid green;\">R2</td></tr>"
        + "</tbody>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb"));
    assertNotNull(rGroup);
    final RTableCell r1c1 = findCell(doc, "r1c1");
    final RTableCell r2c1 = findCell(doc, "r2c1");

    assertTrue(rGroup.borderOverrider.bottomOverridden);
    assertEquals(0, rGroup.getBorderInsets().bottom);

    assertFalse(r2c1.borderOverrider.bottomOverridden);
    assertEquals(px(16), r2c1.getBorderInsets().bottom);

    assertFalse(r1c1.borderOverrider.bottomOverridden);
    assertEquals(px(4), r1c1.getBorderInsets().bottom);
  }

  @Test
  void multiColumnLastRowUsesMinimumBottomBorderAcrossLastRowCells() throws Exception {
    final String html = "<html><body>"
        + "<table id=\"t\">"
        + "<tbody id=\"tb\" style=\"border-bottom: 8px solid red;\">"
        + "<tr>"
        + "<td id=\"r1c1\" style=\"border-bottom: 16px solid blue;\">R1L</td>"
        + "<td id=\"r1c2\" style=\"border-bottom: 16px solid blue;\">R1R</td>"
        + "</tr>"
        + "<tr>"
        + "<td id=\"r2c1\" style=\"border-bottom: 16px solid green;\">R2L</td>"
        + "<td id=\"r2c2\" style=\"border-bottom: 4px solid green;\">R2R</td>"
        + "</tr>"
        + "</tbody>"
        + "</table>"
        + "</body></html>";

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb"));
    assertNotNull(rGroup);
    final RTableCell r1c1 = findCell(doc, "r1c1");
    final RTableCell r1c2 = findCell(doc, "r1c2");
    final RTableCell r2c1 = findCell(doc, "r2c1");
    final RTableCell r2c2 = findCell(doc, "r2c2");

    assertFalse(rGroup.borderOverrider.bottomOverridden);
    assertEquals(px(8), rGroup.getBorderInsets().bottom);

    assertTrue(r2c1.borderOverrider.bottomOverridden);
    assertEquals(0, r2c1.getBorderInsets().bottom);

    assertTrue(r2c2.borderOverrider.bottomOverridden);
    assertEquals(0, r2c2.getBorderInsets().bottom);

    assertFalse(r1c1.borderOverrider.bottomOverridden);
    assertEquals(px(16), r1c1.getBorderInsets().bottom);

    assertFalse(r1c2.borderOverrider.bottomOverridden);
    assertEquals(px(16), r1c2.getBorderInsets().bottom);
  }

  @Test
  void rowGroupBottomBorderMarginAllocatesFullSpaceBeforeNextRowGroup() throws Exception {
    final String html = """
        <html><body>
        <table id="t" cellspacing="0">
          <tbody id="tb1" style="border-bottom: 12px solid red;">
            <tr><td id="c1" style="border-bottom: 8px solid blue; padding: 0;"><div style="height: 20px;"></div></td></tr>
          </tbody>
          <tbody id="tb2">
            <tr><td id="c2" style="padding: 0;"><div style="height: 20px;"></div></td></tr>
          </tbody>
        </table>
        </body></html>
        """;

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup1 = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb1"));
    assertNotNull(rGroup1);
    final RTableCell c1 = findCell(doc, "c1");
    final RTableCell c2 = findCell(doc, "c2");

    assertFalse(rGroup1.borderOverrider.bottomOverridden);
    assertTrue(c1.borderOverrider.bottomOverridden);
    assertEquals(px(12), rGroup1.getBorderInsets().bottom);
    assertEquals(c1.getY() + c1.getHeight() + px(12), c2.getY());
  }

  @Test
  void rowGroupTopAndBottomMarginsAreSymmetricWhenOverridingCellBorders() throws Exception {
    final String html = """
        <html><body>
        <table id="tTop" cellspacing="0">
          <tbody id="tbTop" style="border-top: 12px solid red;">
            <tr><td id="cTop" style="border-top: 8px solid blue; padding: 0;"><div style="height: 20px;"></div></td></tr>
          </tbody>
        </table>
        <table id="tBottom" cellspacing="0">
          <tbody id="tbBottom" style="border-bottom: 12px solid red;">
            <tr><td id="cBottom" style="border-bottom: 8px solid blue; padding: 0;"><div style="height: 20px;"></div></td></tr>
          </tbody>
        </table>
        </body></html>
        """;

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable tTop = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("tTop")).getUINode());
    final RTable tBottom = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("tBottom")).getUINode());
    final RTableRowGroup rGroupBottom = findRowGroup(tBottom, (HTMLElementImpl) doc.getElementById("tbBottom"));
    assertNotNull(rGroupBottom);
    final RTableCell cBottom = findCell(doc, "cBottom");

    assertEquals(tTop.getHeight(), tBottom.getHeight());
    assertEquals(cBottom.getHeight() + px(12), tBottom.getHeight());
    assertEquals(tBottom.getHeight(),
        rGroupBottom.getY() + rGroupBottom.getHeight() + rGroupBottom.getBorderInsets().bottom);
  }

  @Test
  void rowGroupBottomBorderMarginIsZeroWhenOverriddenByThickerCellBorder() throws Exception {
    final String html = """
        <html><body>
        <table id="t" cellspacing="0">
          <tbody id="tb1" style="border-bottom: 8px solid red;">
            <tr><td id="c1" style="border-bottom: 12px solid blue; padding: 0;"><div style="height: 20px;"></div></td></tr>
          </tbody>
          <tbody id="tb2">
            <tr><td id="c2" style="padding: 0;"><div style="height: 20px;"></div></td></tr>
          </tbody>
        </table>
        </body></html>
        """;

    final HTMLDocumentImpl doc = layoutHtml(html, 400, 300);
    final RTable table = assertInstanceOf(RTable.class, ((HTMLElementImpl) doc.getElementById("t")).getUINode());
    final RTableRowGroup rGroup1 = findRowGroup(table, (HTMLElementImpl) doc.getElementById("tb1"));
    assertNotNull(rGroup1);
    final RTableCell c1 = findCell(doc, "c1");
    final RTableCell c2 = findCell(doc, "c2");

    assertTrue(rGroup1.borderOverrider.bottomOverridden);
    assertEquals(0, rGroup1.getBorderInsets().bottom);
    assertFalse(c1.borderOverrider.bottomOverridden);
    assertEquals(c1.getY() + c1.getHeight(), c2.getY());
  }
}
