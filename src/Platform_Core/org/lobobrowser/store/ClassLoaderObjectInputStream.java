/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    version 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: lobochief@users.sourceforge.net
 */
package org.lobobrowser.store;

import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.io.Serializable;
import java.security.AccessController;
import java.security.PrivilegedAction;
import java.util.Objects;

public class ClassLoaderObjectInputStream extends ObjectInputStream {

  public static final int DEFAULT_MAX_DEPTH = 32;
  public static final long DEFAULT_MAX_REFS = 100_000L;
  public static final long DEFAULT_MAX_ARRAY_LENGTH = 65_536L;
  public static final long DEFAULT_MAX_BYTES = 16L * 1024 * 1024;

  private static final ObjectInputFilter DEFAULT_LIMIT_FILTER = ObjectInputFilter.Config.createFilter(
      "maxdepth=" + DEFAULT_MAX_DEPTH
          + ";maxrefs=" + DEFAULT_MAX_REFS
          + ";maxarray=" + DEFAULT_MAX_ARRAY_LENGTH
          + ";maxbytes=" + DEFAULT_MAX_BYTES);

  private final ClassLoader classLoader;
  private final Class<?> expectedClass;
  private boolean rootResolved = false;

  public ClassLoaderObjectInputStream(
          final InputStream in,
          final ClassLoader classLoader,
          final Class<?> expectedClass) throws IOException {
    this(in, classLoader, expectedClass, DEFAULT_LIMIT_FILTER);
  }

  public ClassLoaderObjectInputStream(
          final InputStream in,
          final ClassLoader classLoader,
          final Class<?> expectedClass,
          final ObjectInputFilter filter) throws IOException {
    super(in);
    this.classLoader = classLoader;
    this.expectedClass = Objects.requireNonNull(expectedClass, "expectedClass cannot be null");
    final ObjectInputFilter effectiveFilter = Objects.requireNonNull(filter, "filter cannot be null");
    AccessController.doPrivileged((PrivilegedAction<Void>) () -> {
      super.setObjectInputFilter(effectiveFilter);
      return null;
    });
  }

  @Override
  protected Class<?> resolveProxyClass(final String[] interfaces)
          throws IOException, ClassNotFoundException {
    throw new InvalidClassException("Proxy classes are not allowed during deserialization");
  }

  @Override
  protected Class<?> resolveClass(final ObjectStreamClass desc)
          throws IOException, ClassNotFoundException {

    Class<?> resolved =
        Class.forName(desc.getName(), false, this.classLoader);

    if (!rootResolved) {
      rootResolved = true;
      if (!expectedClass.isAssignableFrom(resolved)) {
        throw new InvalidClassException(
            "Unexpected root class during deserialization",
            desc.getName()
        );
      }
    } else if (!Serializable.class.isAssignableFrom(resolved)) {
      throw new InvalidClassException(
          "Unexpected non-serializable field class during deserialization",
          desc.getName()
      );
    }

    return resolved;
  }
}
