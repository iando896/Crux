package crux.ast.types;

import crux.ast.SymbolTable.Symbol;
import crux.ast.*;
import crux.ast.traversal.NullNodeVisitor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * This class will associate types with the AST nodes from Stage 2
 */
public final class TypeChecker {
  private final ArrayList<String> errors = new ArrayList<>();

  public ArrayList<String> getErrors() {
    return errors;
  }

  public void check(DeclarationList ast) {
    //System.out.println("Starting type check");
    var inferenceVisitor = new TypeInferenceVisitor();
    inferenceVisitor.visit(ast);
  }

  /**
   * Helper function, should be used to add error into the errors array
   */
  private void addTypeError(Node n, String message) {
    errors.add(String.format("TypeError%s[%s]", n.getPosition(), message));
  }

  /**
   * Helper function, should be used to record Types if the Type is an ErrorType then it will call
   * addTypeError
   */
  private void setNodeType(Node n, Type ty) {
    ((BaseNode) n).setType(ty);
    if (ty.getClass() == ErrorType.class) {
      var error = (ErrorType) ty;
      addTypeError(n, error.getMessage());
    }
  }

  /**
   * Helper to retrieve Type from the map
   */
  public Type getType(Node n) {
    return ((BaseNode) n).getType();
  }


  /**
   * This calls will visit each AST node and try to resolve it's type with the help of the
   * symbolTable.
   */
  private final class TypeInferenceVisitor extends NullNodeVisitor<Void> {
    @Override
    public Void visit(VarAccess vaccess) {
      //System.out.println("Variable access " + vaccess.getSymbol().getName() + " of type " +  vaccess.getSymbol().getType().toString());
      setNodeType(vaccess, vaccess.getSymbol().getType());
      return null;
    }

    @Override
    public Void visit(ArrayDeclaration arrayDeclaration) {
      //ArrayType arrType = new ArrayType( , arrayDeclaration.getSymbol().getType());
      setNodeType(arrayDeclaration, arrayDeclaration.getSymbol().getType());
      return null;
    }

    //Visit lhs and rhs to confirm type
    //Check that they are same type
    @Override
    public Void visit(Assignment assignment) {
      Expression location = assignment.getLocation();
      Expression value = assignment.getValue();

      location.accept(this);
      value.accept(this);
      Type t1 = getType(location);
      Type t2 = getType(value);
      //t1 = ;
      setNodeType(assignment, t1.assign(t2));
      return null;
    }

    //Validate that break is only called within for loop
    @Override
    public Void visit(Break brk) {
      return null;
    }

    //Visit all parameters
    //Validate all formal params match actual
    //Set to funcType type of call
    @Override
    public Void visit(Call call) {
      Symbol funcSymbol = call.getCallee();
      List<Expression> listExpressions = call.getArguments(); //actual arguments
      TypeList typeList = new TypeList();
      for (Expression e: listExpressions) {
        e.accept(this);
        typeList.append(getType(e));
      }
      //System.out.println(typeList.toString());
      FuncType fT = (FuncType) funcSymbol.getType();
      Type ret = fT.call(typeList);
      if (ret != null) {
        setNodeType(call, ret);
        return null;
      }
      setNodeType(call, fT.getRet());
      return null;
    }

    @Override
    public Void visit(DeclarationList declarationList) {
      List<Node> dl = declarationList.getChildren();
      for (Node d : dl) {
        //System.out.println(d.toString());
        d.accept(this);
      }
      return null;
    }

    //Set to func type
    //Visit all params statements, and visit return value
    //Validate if non void function returns same type and that returns in all cases
    @Override
    public Void visit(FunctionDefinition functionDefinition) {
      //System.out.println("MADE IT");
      Symbol FunctionSymbol = functionDefinition.getSymbol();
      FuncType funcType = (FuncType) FunctionSymbol.getType();
      Type retType = funcType.getRet();

      StatementList FunctionStatements = functionDefinition.getStatements();
      FunctionStatements.accept(this);
      //getChildren and look for return
      setNodeType(functionDefinition, funcType);


      //FuncType myType = new FuncType();
      //if (FunctionSymbol.getType() != )
      return null;
    }

    @Override
    public Void visit(IfElseBranch ifElseBranch) {
      Expression cond = ifElseBranch.getCondition();
      StatementList thenBlock = ifElseBranch.getThenBlock();
      StatementList elseBlock = ifElseBranch.getElseBlock();

      cond.accept(this);
      //System.out.println("Accepting then block");
      thenBlock.accept(this);
      elseBlock.accept(this);

      return null;
    }

    @Override
    public Void visit(ArrayAccess access) {
      //index
      Expression index = access.getIndex();
      index.accept(this);

      ArrayType array = (ArrayType) access.getBase().getType();
      Type ret = array.getBase();
      IntType intType = new IntType();
      intType.index(getType(index));
      setNodeType(access, ret);
      return null;
    }

    @Override
    public Void visit(LiteralBool literalBool) {
      setNodeType(literalBool, new BoolType());
      return null;
    }

    @Override
    public Void visit(LiteralInt literalInt) {
      setNodeType(literalInt, new IntType());
      return null;
    }

    @Override
    public Void visit(For forloop) {
      Assignment init = forloop.getInit();
      Expression cond = forloop.getCond();
      Assignment increment = forloop.getIncrement();
      StatementList body = forloop.getBody();

      init.accept(this);
      cond.accept(this);
      increment.accept(this);
      body.accept(this);

      return null;
    }

    //Enum value < 6 means comparator thus bool expression
    //Type of whatever operation
    @Override
    public Void visit(OpExpr op) {
      OpExpr.Operation oper = op.getOp();
      Expression left = op.getLeft();
      Expression right = op.getRight();
      if (left != null)
        left.accept(this);
      if (right != null)
        right.accept(this);
      Type ret;
//      Type tLeft = getType(left);
//      Type tRight = getType(right);
      if (oper.ordinal() < OpExpr.Operation.ADD.ordinal()) { //comparator
        ret = getType(left).compare(getType(right));
      } else if (oper.ordinal() < OpExpr.Operation.LOGIC_AND.ordinal()) {
        if (oper.ordinal() == OpExpr.Operation.ADD.ordinal())
          ret = getType(left).add(getType(right));
        else if (oper.ordinal() == OpExpr.Operation.SUB.ordinal())
          ret = getType(left).sub(getType(right));
        else if (oper.ordinal() == OpExpr.Operation.MULT.ordinal())
          ret = getType(left).mul(getType(right));
        else
          ret = getType(left).div(getType(right));
      } else {
        if (oper.ordinal() == OpExpr.Operation.LOGIC_AND.ordinal())
          ret = getType(left).and(getType(right));
        else if (oper.ordinal() == OpExpr.Operation.LOGIC_OR.ordinal())
          ret = getType(left).or(getType(right));
        else
          ret = getType(left).not();
      }
//      for (OpExpr.Operation oper: OpExpr.Operation.values()) {
//        if (oper.toString().equals(ctx.op2().getText())) {
//          op = oper;
//        }
//      }
      setNodeType(op, ret);
      return null;
    }

    @Override
    public Void visit(Return ret) {
      Expression val = ret.getValue();
      val.accept(this);
      setNodeType(ret, getType(val));
      return null;
    }

    @Override
    public Void visit(StatementList statementList) {
      List<Node> statements = statementList.getChildren();
      for (Node state: statements) {
        state.accept(this);
      }
      return null;
    }

    @Override
    public Void visit(VariableDeclaration variableDeclaration) {
      setNodeType(variableDeclaration, variableDeclaration.getSymbol().getType());
      return null;
    }
  }
}
