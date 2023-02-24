package crux.ir;

import crux.ast.SymbolTable.Symbol;
import crux.ast.*;
import crux.ast.traversal.NodeVisitor;
import crux.ast.types.*;
import crux.ir.insts.*;

import java.util.*;

//For returning more than one thing
class InstPair {
  private Instruction start;
  private Instruction end;
  private LocalVar destVar;

  //Instruction block
  public InstPair(Instruction startInst, Instruction endInst, LocalVar var1) {
    start = startInst;
    end = endInst;
    destVar = var1;
  }
  public LocalVar getDestVar() {
    return destVar;
  }

  public void setDestVar(LocalVar destVar) {
    this.destVar = destVar;
  }

  public Instruction getStart() {
    return start;
  }

  public Instruction getEnd() {
    return end;
  }

  public void setEnd(Instruction end) {
    this.end = end;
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
    mCurrentProgram.addFunction(f);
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
    InstPair ret = statementList.accept(this);

    //Init start instruction
    mCurrentFunction.setStart((ret != null) ? ret.getStart() : new NopInst());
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
      //Should not return null
      InstPair ret = state.accept(this);
      if (ret != null) {
        if (first) {
          start = ret;
          first = false;
        } else {
          start.getEnd().setNext(0, ret.getStart());
          start.setEnd(ret.getEnd());
        }
      }
    }
    if (start != null)
      return start;
    else {
      Instruction nop = new NopInst();
      return new InstPair(nop, nop, null);
    }

  }

  /**
   * Declarations, could be either local or Global
   */
  @Override
  public InstPair visit(VariableDeclaration variableDeclaration) {
    //Only visits if localVar
    LocalVar varDecl = mCurrentFunction.getTempVar(variableDeclaration.getSymbol().getType()); //what if null
    mCurrentLocalVarMap.put(variableDeclaration.getSymbol(), varDecl);

    Instruction nop = new NopInst();
    return new InstPair(nop, nop, null);
  }

  /**
   * Create a declaration for array and connected it to the CFG??
   */
  @Override
  public InstPair visit(ArrayDeclaration arrayDeclaration) {
    //What do I do with this addressVar???
    //Can only be global
    Symbol tempSym = arrayDeclaration.getSymbol();
    ArrayType tempType = (ArrayType)tempSym.getType();
    GlobalDecl globalDecl = new GlobalDecl(tempSym, IntegerConstant.get(mCurrentProgram, tempType.getExtent()));
    mCurrentProgram.addGlobalVar(globalDecl);

    Instruction nop = new NopInst();
    return new InstPair(nop, nop, null);
  }

  /**
   * LookUp the name in the map(s). For globals, we should do a load to get the value to load into a
   * LocalVar.
   */
  // x = y <- This access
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
      return new InstPair(addressAt, loadingGlobal, tempForGlobal);
    }
    //System.out.println("Varaccess");
    Instruction nop = new NopInst();
    return new InstPair(nop,  nop, localVar);
  }

  /**
   * If the location is a VarAccess to a LocalVar, copy the value to it. If the location is a
   * VarAccess to a global, store the value. If the location is ArrayAccess, store the value.
   */
  @Override
  public InstPair visit(Assignment assignment) {
    //Location is either VarAccess or ArrayAccess
    //System.out.println("Assigning");
    Expression location = assignment.getLocation();
    InstPair lowerValue = assignment.getValue().accept(this);
    //Look in maps
    if ((location instanceof VarAccess) && mCurrentLocalVarMap.containsKey(((VarAccess) location).getSymbol())) {
      //System.out.println("Assigning to local");
      VarAccess va = (VarAccess) location;
      //If assigning to var, need to find value it was assigned and assign that val
      CopyInst copyInst = new CopyInst(mCurrentLocalVarMap.get(va.getSymbol()), lowerValue.getDestVar());
      lowerValue.getEnd().setNext(0, copyInst);

      lowerValue.setDestVar(mCurrentLocalVarMap.get(va.getSymbol()));
      lowerValue.setEnd(copyInst);
    } else if (location instanceof VarAccess) { //Global
      VarAccess va = (VarAccess) location;
      AddressVar destAddress = mCurrentFunction.getTempAddressVar(va.getSymbol().getType());
      AddressAt globalAddress = new AddressAt(destAddress, va.getSymbol());
      lowerValue.getEnd().setNext(0 , globalAddress);

      StoreInst storeInst = new StoreInst(lowerValue.getDestVar(), destAddress);
      globalAddress.setNext(0, storeInst);

      lowerValue.setEnd(storeInst);
    } else {
      ArrayAccess arrayAccess = (ArrayAccess) location;
      InstPair indexInst = arrayAccess.getIndex().accept(this);

      indexInst.getEnd().setNext(0, lowerValue.getStart());
      AddressVar destAddress = mCurrentFunction.getTempAddressVar(((ArrayType)arrayAccess.getBase().getType()).getBase());
      AddressAt globalAddress = new AddressAt(destAddress, arrayAccess.getBase(), indexInst.getDestVar());
      lowerValue.getEnd().setNext(0, globalAddress);

      StoreInst storeInst = new StoreInst(lowerValue.getDestVar(), destAddress);
      globalAddress.setNext(0, storeInst);

      indexInst.setEnd(storeInst);
      return indexInst;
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
    //grabs a function type
    //System.out.println("Function called");
    Symbol callee = call.getCallee();
    List<Expression> args = call.getArguments();

    boolean first = true;
    InstPair returning = null;
    List<LocalVar> params = new ArrayList<>();
    //what if no args
    for (Expression e : args) {
      //Link instructions
      //System.out.println("In loop");
      //Can this be null?
      InstPair argInst = e.accept(this);
      params.add(argInst.getDestVar());
      if (first) {
        returning = argInst;
        first = false;
        continue;
      }
      returning.getEnd().setNext(0, argInst.getStart());
      returning.setEnd(argInst.getEnd());
    }

    if (returning != null) { //Has a list of params
      if (((FuncType)callee.getType()).getRet() instanceof VoidType) {
        //System.out.println("Found voidtype");
        CallInst callInst = new CallInst(callee, params);
        returning.getEnd().setNext(0, callInst);
        returning.setEnd(callInst);
        return returning;
      }
      //System.out.println("Other type");
      LocalVar destVar = mCurrentFunction.getTempVar(callee.getType());
      CallInst callInst = new CallInst(destVar, callee, params);
      //returning.getLastInstruction().setNext(0, callInst);
      returning.getEnd().setNext(0, callInst);
      returning.setEnd(callInst);

      returning.setDestVar(destVar);
      return returning;
    } else {
      if (((FuncType)callee.getType()).getRet() instanceof VoidType) {
        //System.out.println("Found voidtype");
        CallInst callInst = new CallInst(callee, params);
        return new InstPair(callInst, callInst, null);
      }
      //System.out.println("Other type");
      LocalVar destVar = mCurrentFunction.getTempVar(callee.getType());
      CallInst callInst = new CallInst(destVar, callee, params);
      //returning.getLastInstruction().setNext(0, callInst);

      return new InstPair(callInst, callInst, destVar);
    }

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

    if (right == null) {
      //System.out.println("Unary insruction");
      LocalVar result = mCurrentFunction.getTempVar(new BoolType());
      UnaryNotInst unaryNotInst = new UnaryNotInst(result, leftInst.getDestVar());
      leftInst.getEnd().setNext(0, unaryNotInst);
      leftInst.setEnd(unaryNotInst);
      leftInst.setDestVar(result);
      return leftInst;
    }

    InstPair rightInst = right.accept(this);

    //leftInst.getLastInstruction().setNext(0, rightInst.getStart());
    //leftInst.setEnd(rightInst.getEnd());

    LocalVar tempResult = null;
    Instruction appendedInst = null;
    switch (operation.getOp()) {
      case EQ:
        //should always be bool
        tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.EQ, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case GE:
        tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.GE, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case GT:
        tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.GT, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case LT:
        tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.LT, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case LE:
        tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.LE, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case NE:
        tempResult = mCurrentFunction.getTempVar(new BoolType());
        appendedInst = new CompareInst(tempResult, CompareInst.Predicate.NE, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case ADD:
        tempResult = mCurrentFunction.getTempVar(new IntType());
        appendedInst = new BinaryOperator(BinaryOperator.Op.Add, tempResult, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case SUB:
        tempResult = mCurrentFunction.getTempVar(new IntType());
        appendedInst = new BinaryOperator(BinaryOperator.Op.Sub, tempResult, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case DIV:
        tempResult = mCurrentFunction.getTempVar(new IntType());
        appendedInst = new BinaryOperator(BinaryOperator.Op.Div, tempResult, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case MULT:
        tempResult = mCurrentFunction.getTempVar(new IntType());
        appendedInst = new BinaryOperator(BinaryOperator.Op.Mul, tempResult, leftInst.getDestVar(), rightInst.getDestVar());
        break;
      case LOGIC_OR:
        //check if one var evaluates to true then immediately return true
        //otherwise evaluates to false
        //LiteralBool lb = new LiteralBool()
        LocalVar orResult = mCurrentFunction.getTempVar(new BoolType());
        //LocalVar storeBool = mCurrentFunction.getTempVar(new BoolType());

        CopyInst cpyLeft = new CopyInst(orResult, leftInst.getDestVar());
        CopyInst cpyRight = new CopyInst(orResult, rightInst.getDestVar());
        JumpInst jumpOr = new JumpInst(orResult);
        NopInst mergeOr = new NopInst();

        leftInst.getEnd().setNext(0, cpyLeft);
        //storeTrue.setNext(0, compareLeftOr);
        //compareLeftOr.setNext(0, jumpOr);
        jumpOr.setNext(1, mergeOr);
        jumpOr.setNext(0, rightInst.getStart());
        rightInst.getEnd().setNext(0, cpyRight);

        cpyLeft.setNext(0, jumpOr);
        cpyRight.setNext(0, mergeOr);

        leftInst.setEnd(mergeOr);
        leftInst.setDestVar(orResult);
        return leftInst;
      case LOGIC_AND:
        //check if any is false then return
        //otherwise true
        //tempResult = mCurrentFunction.getTempVar(new BoolType());

        LocalVar andResult = mCurrentFunction.getTempVar(new BoolType());

        CopyInst cpyLeftAnd = new CopyInst(andResult, leftInst.getDestVar());
        CopyInst cpyRightAnd = new CopyInst(andResult, rightInst.getDestVar());
//        CompareInst compareLeft = new CompareInst(result, CompareInst.Predicate.EQ, leftInst.getDestVar(), boolVar);
//        CompareInst compareRight = new CompareInst(result, CompareInst.Predicate.EQ, rightInst.getDestVar(), boolVar);
        JumpInst jumpAnd = new JumpInst(andResult);
        NopInst merge = new NopInst();

        leftInst.getEnd().setNext(0, cpyLeftAnd);
        cpyLeftAnd.setNext(0, jumpAnd);
        rightInst.getEnd().setNext(0, cpyRightAnd);
        cpyRightAnd.setNext(0, merge);

        jumpAnd.setNext(1, rightInst.getStart());
        jumpAnd.setNext(0, merge);
        leftInst.setEnd(merge);
        leftInst.setDestVar(andResult);
        return leftInst;
    }
    //rightInst.getLastInstruction().setNext(0, appendedInst);
    leftInst.getEnd().setNext(0, rightInst.getStart());
    rightInst.getEnd().setNext(0, appendedInst);
    leftInst.setEnd(appendedInst);

    leftInst.setDestVar(tempResult);
    return leftInst;
  }

//  private InstPair visit(Expression expression) {
//    //Lower expression?
//    return null;
//  }

  /**
   * It should compute the address into the array, do the load, and return the value in a LocalVar.
   */
  @Override
  public InstPair visit(ArrayAccess access) { //accessed from rhs
    //Get address somehow/Calculate address
    AddressVar tempAddressVar = mCurrentFunction.getTempAddressVar(((ArrayType)access.getBase().getType()).getBase());
    InstPair indexInst = access.getIndex().accept(this);

    AddressAt addressAt = new AddressAt(tempAddressVar, access.getBase(), indexInst.getDestVar());
    //indexInst.getLastInstruction().setNext(0, addressAt);
    indexInst.getEnd().setNext(0, addressAt);
    //Load instruction
//    System.out.println("Base: " + access.getBase().toString());
//    System.out.println("Receiving type: " + ((ArrayType)access.getBase().getType()).getBase().toString());
    LocalVar temp = mCurrentFunction.getTempVar(((ArrayType)access.getBase().getType()).getBase());
    LoadInst loadInst = new LoadInst(temp, addressAt.getDst());
    addressAt.setNext(0, loadInst);

    indexInst.setEnd(loadInst);
    indexInst.setDestVar(temp);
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
    return new InstPair(cpyLiteral, cpyLiteral, tempVar);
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
    return new InstPair(cpyLiteral, cpyLiteral, tempVar);
  }

  /**
   * Lower a Return.
   */
  @Override
  public InstPair visit(Return ret) {
//    Expression
    //System.out.println("Visiting return");
    InstPair retExp = ret.getValue().accept(this);
    ReturnInst returnInst = new ReturnInst(retExp.getDestVar());
    retExp.getEnd().setNext(0, returnInst);
    retExp.setEnd(returnInst);
    return retExp;
  }

  /**
   * Break Node
   */
  @Override
  public InstPair visit(Break brk) { //TODO: Check for break in for loop
    //Return a jump inst
    return null;
  }

  /**
   * Implement If Then Else statements.
   */
  @Override
  public InstPair visit(IfElseBranch ifElseBranch) {
    //Then instr stored in 1
    InstPair cond = ifElseBranch.getCondition().accept(this);

    JumpInst jumpInst = new JumpInst(cond.getDestVar());

    InstPair thenBlock = ifElseBranch.getThenBlock().accept(this);

    InstPair elseBlock = ifElseBranch.getElseBlock().accept(this);

    NopInst merge = new NopInst();

    cond.getEnd().setNext(0, jumpInst);
    jumpInst.setNext(1, thenBlock.getStart());
    jumpInst.setNext(0, elseBlock.getStart());
    thenBlock.getEnd().setNext(0, merge);
    elseBlock.getEnd().setNext(0, merge);

    cond.setEnd(merge);
    return cond;
  }

  /**
   * Implement for loops.
   */
  @Override
  public InstPair visit(For loop) {
    //create all instructions then jump instructions
    //Assigning val
    InstPair init = loop.getInit().accept(this);
    //Check condition
    InstPair condition = loop.getCond().accept(this);

    JumpInst jumpInst = new JumpInst(condition.getDestVar());

    InstPair statements = loop.getBody().accept(this);
    NopInst end = new NopInst();

    InstPair inc = loop.getIncrement().accept(this);

    init.getEnd().setNext(0, condition.getStart());
    condition.getEnd().setNext(0, jumpInst);
    jumpInst.setNext(1, statements.getStart());
    jumpInst.setNext(0, end);
    statements.getEnd().setNext(0, inc.getStart());
    inc.getEnd().setNext(0, condition.getStart());

    init.setEnd(end);
    return init;
  }
}
