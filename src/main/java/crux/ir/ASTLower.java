package crux.ir;

import crux.ast.SymbolTable.Symbol;
import crux.ast.*;
import crux.ast.OpExpr.Operation;
import crux.ast.traversal.NodeVisitor;
import crux.ast.types.*;
import crux.ir.insts.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

//For returning more than one thing
class InstPair {
  private Instruction first;
  private LocalVar var;
  private Instruction second;

  public InstPair() {
    first = null;
    second = null;
    var = null;
  }

  public InstPair(Instruction firstInst, LocalVar var1, Instruction secondInst) {
    first = firstInst;
    var = var1;
    second = secondInst;
  }
  public void setFirst(Instruction first) {
    this.first = first;
  }

  public Instruction getFirst() {
    return first;
  }

  public void setSecond(Instruction second) {
    this.second = second;
  }

  public Instruction getSecond() {
    return second;
  }

  public Instruction getLastInstruction() {
    Instruction curr = first;
    for (; curr.getNext(0) != null; curr = curr.getNext(0)) {
    }
    return curr;
  }
}


/**
 * Convert AST to IR and build the CFG
 */
public final class ASTLower implements NodeVisitor<InstPair> {
  private Program mCurrentProgram = null;
  private Function mCurrentFunction = null;

  private Map<Symbol, LocalVar> mCurrentLocalVarMap = null; //Stack

  /**
   * A constructor to initialize member variables
   */
  public ASTLower() {}

  public Program lower(DeclarationList ast) {
    visit(ast);
    return mCurrentProgram;
  }

  @Override
  public InstPair visit(DeclarationList declarationList) {
    mCurrentProgram = new Program();
    //mCurrentGlobalVarMap = new HashMap<>();
    //get children
    //lower or add to program
    List<Node> children = declarationList.getChildren();

    //should we add declarations here?
    for (Node n : children) {
      if (n instanceof VariableDeclaration) {
        //Screw AddressVar I dont get it
        Symbol s = ((VariableDeclaration) n).getSymbol();
        GlobalDecl globalDecl = new GlobalDecl(s, IntegerConstant.get(mCurrentProgram, 1));
        mCurrentProgram.addGlobalVar(globalDecl);
        //mCurrentGlobalVarMap.put(s, mCurrentFunction.getTempAddressVar(s.getType()));
        continue;
      }

      n.accept(this);
//      if(ret != null) {
//        GlobalDecl globalDecl = new GlobalDecl(, null);
//      }
    }
    return null;
  }

  /**
   * This visitor should create a Function instance for the functionDefinition node, add parameters
   * to the localVarMap, add the function to the program, and init the function start Instruction.
   */
  @Override
  public InstPair visit(FunctionDefinition functionDefinition) {
    //Create function instance
    mCurrentLocalVarMap = new HashMap<>();
    Function f = new Function(functionDefinition.getSymbol().getName(), (FuncType) functionDefinition.getSymbol().getType());
    mCurrentFunction = f;


    List<Symbol> paramList = functionDefinition.getParameters();

    List<LocalVar> args = new ArrayList<>();
    for(Symbol s: paramList) {
      LocalVar temp = mCurrentFunction.getTempVar(s.getType());
      mCurrentLocalVarMap.put(s, temp); //to use for instructions
      args.add(temp);
    }
    mCurrentFunction.setArguments(args);

    StatementList statementList = functionDefinition.getStatements();
    InstPair ret = statementList.accept(this); //what should this return?

    mCurrentProgram.addFunction(f);

    //Init start instruction
    mCurrentFunction.setStart((ret != null) ? ret.getFirst() : new NopInst());
    return null;
  }

  @Override
  public InstPair visit(StatementList statementList) {
    //visit each statement
    //Link instructions?
    List<Node> statements = statementList.getChildren();
    boolean first = true;
    InstPair start = null;
    for (Node state: statements) {
      InstPair ret = state.accept(this);
      if (first)
        start = ret;
      else
        start.getLastInstruction().setNext(0, ret.getFirst());

      first = false;
    }
    return start;
  }

  /**
   * Declarations, could be either local or Global
   */
  @Override
  public InstPair visit(VariableDeclaration variableDeclaration) {
    //If visited in a declaration list: Global
    //else: local
    //Generate both and set depending on who called?
    LocalVar ret = mCurrentFunction.getTempVar(variableDeclaration.getSymbol().getType());
    mCurrentLocalVarMap.put(variableDeclaration.getSymbol(), ret);
    return null;
  }

  /**
   * Create a declaration for array and connected it to the CFG??
   */
  @Override
  public InstPair visit(ArrayDeclaration arrayDeclaration) {
    //What do I do with this addressVar???
    //Can only be global
//    ArrayType at = (ArrayType) arrayDeclaration.getSymbol().getType();
//    AddressVar ret = mCurrentFunction.getTempAddressVar(at.getBase());

    Symbol tempSym = arrayDeclaration.getSymbol();
    ArrayType tempType = (ArrayType)tempSym.getType();
    GlobalDecl globalDecl = new GlobalDecl(tempSym, IntegerConstant.get(mCurrentProgram, tempType.getExtent()));
    mCurrentProgram.addGlobalVar(globalDecl);

    return null;
  }

  /**
   * LookUp the name in the map(s). For globals, we should do a load to get the value to load into a
   * LocalVar.
   */
  @Override
  public InstPair visit(VarAccess name) { //Only reach if on rhs
    //Find in map
    //Load global to temp var, so you can operate on something else
    return null;
  }

  /**
   * If the location is a VarAccess to a LocalVar, copy the value to it. If the location is a
   * VarAccess to a global, store the value. If the location is ArrayAccess, store the value.
   */
  @Override
  public InstPair visit(Assignment assignment) {
    //Location is either VarAccess or ArrayAccess
    Expression location = assignment.getLocation();

    InstPair ret = assignment.getValue().accept(this);
    //Value will be stored in tempvar
    //Find local var

    if (location instanceof VarAccess) {
      //CopyInst copyInst = new CopyInst(, );
      VarAccess va = (VarAccess) location;
      if (mCurrentLocalVarMap.containsKey(va.getSymbol())) { //Local var
        ret.getFirst().setNext(0, new CopyInst(mCurrentLocalVarMap.get(va.getSymbol()), ));
      }
    } else {

    }
    //Look in maps
    return null;
  }

  /**
   * Lower a Call.
   */
  @Override
  public InstPair visit(Call call) {
    //Look for function in program set arguments
    //Swap temp vars?
    //set instruction to the function defined
    return null;
  }

  /**
   * Handle operations like arithmetics and comparisons. Also handle logical operations (and,
   * or, not).
   */
  @Override
  public InstPair visit(OpExpr operation) {
    //
    return null;
  }

  private InstPair visit(Expression expression) {
    //Lower expression?
    return null;
  }

  /**
   * It should compute the address into the array, do the load, and return the value in a LocalVar.
   */
  @Override
  public InstPair visit(ArrayAccess access) {
    //Get address somehow
    AddressVar arrayAddress = mCurrentFunction.getTempAddressVar(access.getBase().getType());
    //Load instruction
    LocalVar temp =
    LoadInst loadInst = new LoadInst(mCurrentFunction.getTempVar(access.getBase().getType()), arrayAddress);
    return new InstPair(loadInst, null);
  }

  /**
   * Copy the literal into a tempVar
   */
  @Override
  public InstPair visit(LiteralBool literalBool) {
    //Generate tempvar that doesn't need to be mapped but does need to be used
    LocalVar tempVar = mCurrentFunction.getTempVar(new BoolType());

    BooleanConstant booleanConstant = BooleanConstant.get(mCurrentProgram, literalBool.getValue());
    CopyInst cpyLiteral = new CopyInst(tempVar, booleanConstant);
    //WHAT DO WITH INST?
    return new InstPair(cpyLiteral, tempVar, null);
  }

  /**
   * Copy the literal into a tempVar
   */
  @Override
  public InstPair visit(LiteralInt literalInt) {
    //Generate tempvar
    LocalVar tempVar = mCurrentFunction.getTempVar(new IntType());

    IntegerConstant intConstant = IntegerConstant.get(mCurrentProgram, literalInt.getValue());
    CopyInst cpyLiteral = new CopyInst(tempVar, intConstant);
    //WHAT DO WITH INST?
    return new InstPair(cpyLiteral, tempVar, null);
  }

  /**
   * Lower a Return.
   */
  @Override
  public InstPair visit(Return ret) {
    return null;
  }

  /**
   * Break Node
   */
  @Override
  public InstPair visit(Break brk) {
    return null;
  }

  /**
   * Implement If Then Else statements.
   */
  @Override
  public InstPair visit(IfElseBranch ifElseBranch) {
    return null;
  }

  /**
   * Implement for loops.
   */
  @Override
  public InstPair visit(For loop) {
    return null;
  }
}
