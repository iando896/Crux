package crux.ast.types;

import java.util.Iterator;

/**
 * The field args is a TypeList with a type for each param. The type ret is the type of the function
 * return. The function return could be int, bool, or void. This class should implement the call
 * method.
 */
public final class FuncType extends Type implements java.io.Serializable {
  static final long serialVersionUID = 12022L;

  private TypeList args;
  private Type ret;

  public FuncType(TypeList args, Type returnType) {
    this.args = args;
    this.ret = returnType;
  }

  public Type getRet() {
    return ret;
  }

  public TypeList getArgs() {
    return args;
  }
  @Override
  Type call(Type args) {
//    Iterator<Type> checkparamIt = this.args.iterator();
//    while (checkparamIt.hasNext()) {
//      Type paramT = checkparamIt.next();
//      System.out.println(paramT.toString());
//    }
    TypeList argList = (TypeList) args;
    if (this.args.size() != argList.size()) {
      return new ErrorType("Expected " + this.args.size() + " argument(s). Got " + argList.size());
    }

    Iterator<Type> actualIt = argList.iterator();
    Iterator<Type> paramIt = this.args.iterator();
    while (actualIt.hasNext()) {
      Type actualT = actualIt.next();
      Type paramT = paramIt.next();
      if (actualT.getClass() != paramT.getClass()) {
        return super.call(args);
      }
    }

    return null;
  }
  @Override
  public String toString() {
    return "func(" + args + "):" + ret;
  }
}
