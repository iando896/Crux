package crux.ast.types;

/**
 * Types for Booleans values This should implement the equivalent methods along with and,or, and not
 * equivalent will check if the param is instance of BoolType
 */
public final class BoolType extends Type implements java.io.Serializable {
  static final long serialVersionUID = 12022L;

  @Override
  Type and(Type source){
    if (this.equivalent(source))
      return new BoolType();
    return super.and(source);
  }
  @Override
  Type or(Type source){
    if (this.equivalent(source))
      return new BoolType();
    return super.or(source);
  }
  @Override
  Type not(){
    return new BoolType();
  }
  @Override
  Type assign(Type source) {
    if (this.equivalent(source))
      return new BoolType();
    return super.assign(source);
  }
  @Override
  Type compare(Type that) {
    if (this.equivalent(that))
      return new BoolType();
    return super.compare(that);
  }
  boolean equivalent(Type source) {
    return (source instanceof BoolType);
  }
  @Override
  public String toString() {
    return "bool";
  }
}
