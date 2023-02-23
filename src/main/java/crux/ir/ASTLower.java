package crux.ir;

import crux.ast.SymbolTable.Symbol;
import crux.ast.*;
import crux.ast.OpExpr.Operation;
import crux.ast.traversal.NodeVisitor;
import crux.ast.types.*;
import crux.ir.insts.*;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

//For returning more than one thing
class InstPair {
  private Instruction first;
  private LocalVar var;


  public InstPair() {
    first = null;
    var = null;
  }

  //Kind of like an instruction block
  public InstPair(Instruction firstInst, LocalVar var1) {
    first = firstInst;
    var = var1;
  }
//  public void setFirst(Instruction first) {
//    this.first = first;
//  }

  public LocalVar getVar() {
    return var;
  }

  public void setVar(LocalVar var) {
    this.var = var;
  }

  public Instruction getFirst() {
    return first;
  }

//  public void setSecond(Instruction second) {
//    this.second = second;
//  }
//
//  public Instruction getSecond() {
//    return second;
//  }

  //How does this work with jump???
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

  private Map<Symbol, LocalVar> mCurrentLocalVarMap = null; //Maps local var to tempVar holding their value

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

    //get children
    //lower or add to program
    List<Node> children = declarationList.getChildren();

    //should we add declarations here?
    for (Node n : children) {
      if (n instanceof VariableDeclaration) {
        //Screw AddressVar I dont get it
        //Create global declaration for varDeclaration in list
        Symbol s = ((VariableDeclaration) n).getSymbol();
        GlobalDecl globalDecl = new GlobalDecl(s, IntegerConstant.get(mCurrentProgram, 1));
        mCurrentProgram.addGlobalVar(globalDecl);
        continue;
      }

      n.accept(this);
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
    Function f = new Function(functionDefinition.getSymbol().getName(),
                              (FuncType) functionDefinition.getSymbol().getType());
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
    //Only visits if localVar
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
    LocalVar localVar = mCurrentLocalVarMap.get(name.getSymbol());
    if (localVar == null) { //global var
      AddressVar destAddress = mCurrentFunction.getTempAddressVar(name.getSymbol().getType());
      AddressAt addressAt = new AddressAt(destAddress, name.getSymbol());

      LocalVar tempForGlobal = mCurrentFunction.getTempVar(name.getSymbol().getType());

      LoadInst loadingGlobal = new LoadInst(tempForGlobal, destAddress);
      addressAt.setNext(0, loadingGlobal);
      return new InstPair(addressAt, tempForGlobal);
    }
    return new InstPair(new NopInst(), localVar);

  }

  /**
   * If the location is a VarAccess to a LocalVar, copy the value to it. If the location is a
   * VarAccess to a global, store the value. If the location is ArrayAccess, store the value.
   */
  @Override
  public InstPair visit(Assignment assignment) {
    //Location is either VarAccess or ArrayAccess
    Expression location = assignment.getLocation();

    //Where should the expression temp store its value
    InstPair lowerValue = assignment.getValue().accept(this);
    //Value will be stored in tempvar

//    Instruction returning = lowerValue.getFirst();
//    LocalVar retVar = lowerValue.getVar();

    //Look in maps
    if ((location instanceof VarAccess) && mCurrentLocalVarMap.containsKey(((VarAccess) location).getSymbol())) {
      VarAccess va = (VarAccess) location;
      //If assigning to var, need to find value it was assigned and assign that val
      //retVar = ;
      CopyInst copyInst = new CopyInst(mCurrentLocalVarMap.get(va.getSymbol()), ((CopyInst)lowerValue.getFirst()).getSrcValue());
      lowerValue.getLastInstruction().setNext(0, copyInst);
      lowerValue.setVar(mCurrentLocalVarMap.get(va.getSymbol()));
    } else if (location instanceof VarAccess) {
//      Global
      VarAccess va = (VarAccess) location;
      AddressVar destAddress = mCurrentFunction.getTempAddressVar(va.getSymbol().getType());
      AddressAt globalAddress = new AddressAt(destAddress, va.getSymbol());
      lowerValue.getLastInstruction().setNext(0 , globalAddress);

      StoreInst storeInst = new StoreInst(lowerValue.getVar(), destAddress);
      globalAddress.setNext(0, storeInst);

      //lowerValue.setVar();
    } else {
      ArrayAccess arrayAccess = (ArrayAccess) location;

      InstPair indexInst = arrayAccess.getIndex().accept(this);
      lowerValue.getLastInstruction().setNext(0 , indexInst.getFirst());

      AddressVar destAddress = mCurrentFunction.getTempAddressVar(arrayAccess.getBase().getType());
      AddressAt globalAddress = new AddressAt(destAddress, arrayAccess.getBase(), indexInst.getVar());
      indexInst.getLastInstruction().setNext(0, globalAddress);

      StoreInst storeInst = new StoreInst(lowerValue.getVar(), destAddress);
      globalAddress.setNext(0, storeInst);

      //indexInst.setVar(retVar);
      //return indexInst;
    }


    return lowerValue;
  }

  /**
   * Lower a Call.
   */
  @Override
  public InstPair visit(Call call) {
    //Look for function in program set arguments
    //Swap temp vars?
    //set instruction to the function defined
    //Regenerate instructions??
    //grabs a function type
    Iterator<Function> it = mCurrentProgram.getFunctions();
    while(it.hasNext()) {
      Function f = it.next();

      if (f.getName() == call.getCallee().getName()) {
        List<Expression> args = call.getArguments();
        boolean first = true;
        InstPair returning = null;
        for (Expression e : args) {
          //Link instructions
          InstPair argInst = e.accept(this);
          if (first) {
            returning = argInst;
          }
          returning.getLastInstruction().setNext(0, argInst.getFirst());
          first = false;
        }
        returning.getLastInstruction().setNext(0, f.getStart());
        return new InstPair(returning.getFirst(), null);
      }
    }
    //must generate instruction for built in
    return new InstPair(new NopInst(), null);
  }

  /**
   * Handle operations like arithmetics and comparisons. Also handle logical operations (and,
   * or, not).
   */
  @Override
  public InstPair visit(OpExpr operation) {
    //Lower both sides and combine instructions
    Expression left = operation.getLeft();
    Expression right = operation.getRight();

    InstPair leftInst = left.accept(this);
    InstPair rightInst = right.accept(this);

    leftInst.getLastInstruction().setNext(0, rightInst.getFirst());


    Instruction appendedInst = null;
    switch (operation.getOp()) {
      case EQ:
        //should always be bool
        LocalVar tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.EQ, leftInst.getVar(), rightInst.getVar());
        break;
      case GE:
        LocalVar tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.GE, leftInst.getVar(), rightInst.getVar());
        break;
      case GT:
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.GT, leftInst.getVar(), rightInst.getVar());
      case LT:
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.LT, leftInst.getVar(), rightInst.getVar());
      case LE:
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.LE, leftInst.getVar(), rightInst.getVar());
      case NE:
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.NE, leftInst.getVar(), rightInst.getVar());
      case ADD:
        appendedInst = new BinaryOperator(BinaryOperator.Op.Add,tempResult, leftInst.getVar(), rightInst.getVar());
      case SUB:
        appendedInst = new BinaryOperator(BinaryOperator.Op.Sub,tempResult, leftInst.getVar(), rightInst.getVar());
      case DIV:
        appendedInst = new BinaryOperator(BinaryOperator.Op.Div,tempResult, leftInst.getVar(), rightInst.getVar());
      case MULT:
        appendedInst = new BinaryOperator(BinaryOperator.Op.Mul,tempResult, leftInst.getVar(), rightInst.getVar());
      case LOGIC_OR:
        //check if one var evaluates to true
        //compare to true
      case LOGIC_AND:
      default:
        appendedInst = new UnaryNotInst(tempResult, leftInst.getVar());
    }
    rightInst.getLastInstruction().setNext(0, appendedInst);

    return leftInst;
  }

  private InstPair visit(Expression expression) {
    //Lower expression?
    return null;
  }

  /**
   * It should compute the address into the array, do the load, and return the value in a LocalVar.
   */
  @Override
  public InstPair visit(ArrayAccess access) { //accessed from rhs
    //Get address somehow/Calculate address
    AddressVar tempAddressVar = mCurrentFunction.getTempAddressVar(access.getBase().getType());
    InstPair indexInst = access.getIndex().accept(this);

    AddressAt addressAt = new AddressAt(tempAddressVar, access.getBase(), indexInst.getVar());
    indexInst.getLastInstruction().setNext(0, addressAt);
    //Load instruction
    LocalVar temp = mCurrentFunction.getTempVar(access.getBase().getType());
    LoadInst loadInst = new LoadInst(temp, addressAt.getDst());
    addressAt.setNext(0, loadInst);

    indexInst.setVar(temp);
    return indexInst;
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
    return new InstPair(cpyLiteral, tempVar);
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
    return new InstPair(cpyLiteral, tempVar);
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
    //
    return null;
  }

  /**
   * Implement for loops.
   */
  @Override
  public InstPair visit(For loop) {
    //create all instructions then jump instructions
    return null;
  }
}
