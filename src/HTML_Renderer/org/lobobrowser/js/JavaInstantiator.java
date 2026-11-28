package org.lobobrowser.js;

import java.lang.reflect.InvocationTargetException;

public interface JavaInstantiator {
  public Object newInstance(Object[] args)
      throws InstantiationException, IllegalAccessException, NoSuchMethodException, InvocationTargetException;
}
