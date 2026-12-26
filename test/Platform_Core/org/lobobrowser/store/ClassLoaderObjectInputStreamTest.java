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
package org.lobobrowser.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ClassLoaderObjectInputStreamTest {

  private static final class Holder implements Serializable {
    private static final long serialVersionUID = 1L;
    final Object value;

    Holder(final Object value) {
      this.value = value;
    }
  }

  private static final class Node implements Serializable {
    private static final long serialVersionUID = 1L;
    final Node next;

    Node(final Node next) {
      this.next = next;
    }
  }

  private static final class SerializableHandler implements InvocationHandler, Serializable {
    private static final long serialVersionUID = 1L;

    @Override
    public Object invoke(final Object proxy, final Method method, final Object[] args) {
      return null;
    }
  }

  private interface SampleInterface {
    void ping();
  }

  private static byte[] serialize(final Object obj) throws IOException {
    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
      oos.writeObject(obj);
    }
    return baos.toByteArray();
  }

  private static Node buildChain(final int depth) {
    Node current = null;
    for (int i = 0; i < depth; i++) {
      current = new Node(current);
    }
    return current;
  }

  @Test
  void validRoundTripWithThreeArgConstructor() throws Exception {
    final byte[] bytes = serialize(new Holder("hello"));

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class)) {
      final Holder restored = (Holder) ois.readObject();
      assertEquals("hello", restored.value);
    }
  }

  @Test
  void validRoundTripWithCustomFilter() throws Exception {
    final byte[] bytes = serialize(new Holder("world"));
    final ObjectInputFilter filter = ObjectInputFilter.Config.createFilter(
        Holder.class.getName() + ";java.lang.String;!*");

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class,
        filter)) {
      final Holder restored = (Holder) ois.readObject();
      assertEquals("world", restored.value);
    }
  }

  @Test
  void wrongRootClassThrowsInvalidClassException() throws Exception {
    final byte[] bytes = serialize(new Node(null));

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void dynamicProxyAsRootIsRejected() throws Exception {
    final Object proxy = Proxy.newProxyInstance(
        SampleInterface.class.getClassLoader(),
        new Class<?>[] { SampleInterface.class, Serializable.class },
        new SerializableHandler());
    final byte[] bytes = serialize(proxy);

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        SampleInterface.class.getClassLoader(),
        Serializable.class)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void dynamicProxyInFieldIsRejected() throws Exception {
    final Object proxy = Proxy.newProxyInstance(
        SampleInterface.class.getClassLoader(),
        new Class<?>[] { SampleInterface.class, Serializable.class },
        new SerializableHandler());
    final byte[] bytes = serialize(new Holder(proxy));

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void customFilterRejectsUnlistedClass() throws Exception {
    final byte[] bytes = serialize(new Holder(Integer.valueOf(42)));
    final ObjectInputFilter filter = ObjectInputFilter.Config.createFilter(
        Holder.class.getName() + ";!*");

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class,
        filter)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void customFilterEnforcesMaxDepth() throws Exception {
    final byte[] bytes = serialize(buildChain(6));
    final ObjectInputFilter filter = ObjectInputFilter.Config.createFilter("maxdepth=4");

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Node.class.getClassLoader(),
        Node.class,
        filter)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void customFilterEnforcesMaxArrayLength() throws Exception {
    final byte[] bytes = serialize(new Holder(new byte[16]));
    final ObjectInputFilter filter = ObjectInputFilter.Config.createFilter("maxarray=8");

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class,
        filter)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void customFilterEnforcesMaxRefs() throws Exception {
    final List<Node> items = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      items.add(new Node(null));
    }
    final byte[] bytes = serialize(new Holder(items));
    final ObjectInputFilter filter = ObjectInputFilter.Config.createFilter("maxrefs=10");

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class,
        filter)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void customFilterEnforcesMaxBytes() throws Exception {
    final byte[] bytes = serialize(new Holder(new byte[256]));
    final ObjectInputFilter filter = ObjectInputFilter.Config.createFilter("maxbytes=128");

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class,
        filter)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void defaultFilterEnforcesMaxDepth() throws Exception {
    final byte[] bytes = serialize(buildChain(ClassLoaderObjectInputStream.DEFAULT_MAX_DEPTH + 2));

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Node.class.getClassLoader(),
        Node.class)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }

  @Test
  void defaultFilterEnforcesMaxArrayLength() throws Exception {
    final byte[] bytes = serialize(new Holder(new byte[(int) ClassLoaderObjectInputStream.DEFAULT_MAX_ARRAY_LENGTH + 1]));

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        Holder.class.getClassLoader(),
        Holder.class)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }
  }
}
