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

package org.lobobrowser.harness;

import java.awt.Point;
import java.awt.Rectangle;
import java.lang.reflect.InvocationTargetException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;

import javax.swing.SwingUtilities;

import org.lobobrowser.html.domimpl.ModelNode;
import org.lobobrowser.html.gui.HtmlPanel;
import org.lobobrowser.html.renderer.BoundableRenderable;
import org.lobobrowser.html.renderer.PositionedRenderable;
import org.lobobrowser.html.renderer.RBlock;
import org.lobobrowser.html.renderer.RBlockViewport;
import org.lobobrowser.html.renderer.RCollection;
import org.lobobrowser.html.renderer.Renderable;
import org.w3c.dom.Element;

/**
 * In-process render-tree diagnostic dumper for {@link HtmlPanel}.
 */
public final class LayoutDumper {

  private static final int MAX_LINES = 2000;

  private LayoutDumper() {
  }

  public static String dumpPanel(final HtmlPanel panel) {
    if (panel == null) {
      return "(null panel)\n";
    }
    final String[] holder = new String[1];
    final Runnable task = () -> {
      final BoundableRenderable root = panel.getBlockRenderable();
      if (root == null) {
        holder[0] = "(no root renderable)\n";
        return;
      }
      final StringBuilder sb = new StringBuilder(1024);
      final int[] lineCount = { 0 };
      final Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
      dumpRenderable(root, 0, sb, lineCount, visited);
      if (lineCount[0] >= MAX_LINES) {
        sb.append("... (truncated at ").append(MAX_LINES).append(" lines)\n");
      }
      holder[0] = sb.toString();
    };

    if (SwingUtilities.isEventDispatchThread()) {
      task.run();
    } else {
      try {
        SwingUtilities.invokeAndWait(task);
      } catch (final InterruptedException ie) {
        Thread.currentThread().interrupt();
        return "(interrupted dumping layout)\n";
      } catch (final InvocationTargetException ite) {
        return "(error dumping layout: " + ite.getCause() + ")\n";
      }
    }
    return holder[0] != null ? holder[0] : "";
  }

  private static void dumpRenderable(
      final Renderable r,
      final int depth,
      final StringBuilder sb,
      final int[] lineCount,
      final Set<Object> visited) {
    if (r == null || lineCount[0] >= MAX_LINES) {
      return;
    }

    if (r instanceof PositionedRenderable) {
      final PositionedRenderable pr = (PositionedRenderable) r;
      if (!visited.add(pr)) {
        return;
      }
      appendIndent(sb, depth);
      sb.append("Positioned[float=").append(pr.isFloat)
          .append(" fixed=").append(pr.isFixed())
          .append(" offset=").append(fmtPoint(pr.getOffset()))
          .append(" visual=").append(fmtRect(pr.getVisualBounds()))
          .append("]\n");
      lineCount[0]++;
      dumpRenderable(pr.renderable, depth + 1, sb, lineCount, visited);
      return;
    }

    if (!(r instanceof BoundableRenderable)) {
      appendIndent(sb, depth);
      sb.append(r.getClass().getSimpleName()).append(describeNode(r.getModelNode())).append('\n');
      lineCount[0]++;
      return;
    }

    final BoundableRenderable br = (BoundableRenderable) r;
    final boolean firstVisit = visited.add(br);
    appendIndent(sb, depth);
    sb.append(br.getClass().getSimpleName())
        .append(describeNode(br.getModelNode()))
        .append(" bounds=").append(fmtRect(br.getBounds()))
        .append(" visual=").append(fmtRect(br.getVisualBounds()));

    if (br.hasExplicitZIndex() || br.getZIndex() != 0) {
      sb.append(" z=").append(br.getZIndex());
    }
    if (br instanceof RBlock) {
      final RBlock rb = (RBlock) br;
      sb.append(" scroll=(h=").append(rb.hasHScrollBar())
          .append(",v=").append(rb.hasVScrollBar()).append(')');
      final RBlockViewport vp = rb.getRBlockViewport();
      if (vp != null) {
        sb.append(" vpVisual=").append(vp.getVisualWidth()).append('x').append(vp.getVisualHeight());
      }
    }
    if (br instanceof RCollection) {
      final Rectangle clip = ((RCollection) br).getClipBounds();
      if (clip != null) {
        sb.append(" clip=").append(fmtRect(clip));
      }
    }
    if (!firstVisit) {
      sb.append(" (cycle)");
    }
    sb.append('\n');
    lineCount[0]++;

    if (!firstVisit || !(br instanceof RCollection)) {
      return;
    }

    final Iterator<? extends Renderable> it = ((RCollection) br).getRenderables(false);
    if (it == null) {
      return;
    }
    while (it.hasNext() && lineCount[0] < MAX_LINES) {
      dumpRenderable(it.next(), depth + 1, sb, lineCount, visited);
    }
  }

  private static String describeNode(final ModelNode node) {
    if (node instanceof Element) {
      final Element el = (Element) node;
      final StringBuilder sb = new StringBuilder();
      sb.append('<').append(el.getTagName());
      final String id = el.getAttribute("id");
      if (id != null && !id.isEmpty()) {
        sb.append('#').append(id);
      }
      final String cls = el.getAttribute("class");
      if (cls != null && !cls.isEmpty()) {
        sb.append('.').append(cls.trim().replaceAll("\\s+", "."));
      }
      sb.append('>');
      return sb.toString();
    }
    return "";
  }

  private static String fmtRect(final Rectangle r) {
    if (r == null) {
      return "null";
    }
    return "(" + r.x + "," + r.y + "," + r.width + "," + r.height + ")";
  }

  private static String fmtPoint(final Point p) {
    if (p == null) {
      return "null";
    }
    return "(" + p.x + "," + p.y + ")";
  }

  private static void appendIndent(final StringBuilder sb, final int depth) {
    for (int i = 0; i < depth; i++) {
      sb.append("  ");
    }
  }
}
