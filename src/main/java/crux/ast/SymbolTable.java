package crux.ast;

import crux.ast.types.*;


import java.io.PrintStream;
import java.util.*;

/**
 * Symbol table will map each symbol from Crux source code to its declaration or appearance in the
 * source. The symbol table is made up of scopes, Each scope is a map which maps an identifier to
 * it's symbol. Scopes are inserted to the table starting from the first scope (Global Scope). The
 * Global scope is the first scope in each Crux program and it contains all the built in functions
 * and names. The symbol table is an ArrayList of scops.
 */
public final class SymbolTable {

  /**
   * Symbol is used to record the name and type of names in the code. Names include function names,
   * global variables, global arrays, and local variables.
   */
  static public final class Symbol implements java.io.Serializable {
    static final long serialVersionUID = 12022L;
    private final String name;
    private final Type type;
    private final String error;

    /**
     *
     * @param name String
     * @param type the Type
     */
    private Symbol(String name, Type type) {
      this.name = name;
      this.type = type;
      this.error = null;
    }

    private Symbol(String name, String error) {
      this.name = name;
      this.type = null;
      this.error = error;
    }

    /**
     *
     * @return String the name
     */
    public String getName() {
      return name;
    }

    /**
     *
     * @return the type
     */
    public Type getType() {
      return type;
    }

    @Override
    public String toString() {
      if (error != null) {
        return String.format("Symbol(%s:%s)", name, error);
      }
      return String.format("Symbol(%s:%s)", name, type);
    }

    public String toString(boolean includeType) {
      if (error != null) {
        return toString();
      }
      return includeType ? toString() : String.format("Symbol(%s)", name);
    }
  }

  private final PrintStream err;
  private final ArrayList<Map<String, Symbol>> symbolScopes = new ArrayList<>();

  private boolean encounteredError = false;

  private int curScope = 0;

  private Stack<Integer> scopeStack = new Stack<>();

  SymbolTable(PrintStream err) {
    this.err = err;
//    Map<String, Symbol> global = new HashMap<>();
//    symbolScopes.add(global);
    //Initialize global scope
    enter();
    //add predefined functions
    System.out.println("Initializing symbol table");
    add(new Position(0), "readInt", new FuncType(new TypeList(), new IntType()));
    add(new Position(0), "readChar", new FuncType(new TypeList(), new IntType()));
    TypeList tlBool = new TypeList();
    tlBool.append(new BoolType());
    add(new Position(0), "printBool", new FuncType(tlBool, new VoidType()));
    TypeList tlInt = new TypeList();
    tlBool.append(new IntType());
    add(new Position(0), "printInt", new FuncType(tlInt, new VoidType()));
    TypeList tlInt1 = new TypeList();
    tlInt.append(new IntType());
    add(new Position(0), "printChar", new FuncType(tlInt1, new VoidType()));
    add(new Position(0), "println", new FuncType(new TypeList(), new VoidType()));
//    System.out.println(scope);
//    for (String s:symbolScopes.get(0).keySet()) {
//      System.out.println(s);
//    }
//    System.out.println();
  }

  boolean hasEncounteredError() {
    return encounteredError;
  }

  /**
   * Called to tell symbol table we entered a new scope.
   */
  int getCurScope() {
    return curScope;
  }
  void enter() {
    //Map<String, Symbol> m = ;
    scopeStack.push(symbolScopes.size());
    symbolScopes.add(new HashMap<String, Symbol>());
  }

  /**
   * Called to tell symbol table we are exiting a scope.
   */

  void exit() {
//    int n = symbolScopes.get(symbolScopes.size() - 1).size();
//    if (n > 0)
//      System.out.println("Scope not ");
    //curScope--;
    scopeStack.pop();
  }

  /**
   * Insert a symbol to the table at the most recent scope. if the name already exists in the
   * current scope that's a declaration error.
   */
  Symbol add(Position pos, String name, Type type) {
    //check that symbol not already in scope
    System.out.printf("Adding name: %s at scope: %d\n", name, scopeStack.peek());
    if (symbolScopes.get(scopeStack.peek()).get(name) != null) {
      err.printf("DeclareSymbolError%s[Could not find %s.]%n", pos, name);
      encounteredError = true;
      return new Symbol(name, "DeclareSymbolError");
    }
    Symbol s = new Symbol(name, type);
    symbolScopes.get(scopeStack.peek()).put(name, s);
    return s;
  }

  /**
   * lookup a name in the SymbolTable, if the name not found in the table it shouold encounter an
   * error and return a symbol with ResolveSymbolError error. if the symbol is found then return it.
   */
  Symbol lookup(Position pos, String name) {
    var symbol = find(name);
    if (symbol == null) {
      err.printf("ResolveSymbolError%s[Could not find %s.]%n", pos, name);
      encounteredError = true;
      return new Symbol(name, "ResolveSymbolError");
    } else {
      return symbol;
    }
  }

  /**
   * Try to find a symbol in the table starting from the most recent scope.
   */
  private Symbol find(String name) {
    //int i = symbolScopes.size() - 1;
    System.out.printf("Finding name: %s starting at scope: %d\n", name, curScope);
//    System.out.println(curScope);
//    System.out.println(name);
    Deque<Integer> copy = new ArrayDeque<Integer>(scopeStack);
    while(!copy.isEmpty()) {
      System.out.printf("Scope: %d\n", copy.peek());
      Symbol s = symbolScopes.get(copy.peek()).get(name);
      if (s != null) {
        return s;
      }
      copy.pop();
    }
//    for (Integer ind : scopeStack) {
//      System.out.printf("Scope: %d", ind);
//      Symbol s = symbolScopes.get(ind).get(name);
//      if (s != null) {
//        return s;
//      }
//    }
    return null;
  }
}
