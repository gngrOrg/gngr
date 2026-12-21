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
package org.lobobrowser.clientlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import javax.swing.JScrollPane;
import javax.swing.JTextArea;

import org.junit.jupiter.api.Test;

class SimpleComponentContentTest {

  @Test
  void oneArgConstructorUsesNullTitleInsteadOfComponentToString() {
    final JScrollPane scrollPane = new JScrollPane(new JTextArea("hello"));
    final SimpleComponentContent content = new SimpleComponentContent(scrollPane) {
      @Override
      public void navigatedNotify() {
      }
    };

    assertNull(content.getTitle());
    assertNull(content.getSourceCode());
  }

  @Test
  void threeArgConstructorPreservesTitleAndSourceCode() {
    final JScrollPane scrollPane = new JScrollPane(new JTextArea("hello"));
    final SimpleComponentContent content = new SimpleComponentContent(scrollPane, "https://example.test/doc.txt", "hello") {
      @Override
      public void navigatedNotify() {
      }
    };

    assertEquals("https://example.test/doc.txt", content.getTitle());
    assertEquals("hello", content.getSourceCode());
  }
}
