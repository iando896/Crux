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
    System.out.println("Starting type check");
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
      //visit(vaccess.);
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
      location.accept(this);
      Expression value = assignment.getValue();
      value.accept(this);
      Type t1 = getType(location);
      Type t2 = getType(value);
      if (t1 != t2) {
        t1 = new ErrorType("Assigning value to different types");
      }
      setNodeType(assignment, t1);
      //if (location.g)
      return null;
    }

    //Validate that break is only called within for loop
    @Override
    public Void visit(Break brk) {
      return null;
    }
    //Visit all parameters
    //Validate all formal params match actual
    //Set to return type of call
    @Override
    public Void visit(Call call) {
      Symbol funcSymbol = call.getCallee();
      List<Expression> listExpressions = call.getArguments();
      for (Expression e: listExpressions) {
        e.accept(this);
      }
      FuncType fT = (FuncType) funcSymbol.getType();
      Type type = fT.getRet();
      TypeList tL = fT.getArgs();
      //Iterator<Type> it =  tL.iterator();
      if (tL.size() != listExpressions.size())
        type = new ErrorType("Amount of arguments do not match parameters");
      int i = 0;
      //type.add();
      for (Type t: tL) {
        if (t != listExpressions.get(i))
            type = new ErrorType("Parameter does not match argument type");
        i++;
      }
      setNodeType(call, type);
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
      List<Symbol> ParamSymbol = functionDefinition.getParameters();
      StatementList FunctionStatements = functionDefinition.getStatements();
      FunctionStatements.accept(this);

      //FunctionStatements.getChildren();
      //List<Node> dl = functionDefinition.getChildren();

      //FuncType myType = new FuncType();
      //if (FunctionSymbol.getType() != )
      return null;
    }

    @Override
    public Void visit(IfElseBranch ifElseBranch) {

      return null;
    }

    @Override
    public Void visit(ArrayAccess access) {
      setNodeType(access, access.getBase().getType());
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
      return null;
    }

    //Enum value < 6 means comparator thus bool expression
    //Type of whatever operation
    @Override
    public Void visit(OpExpr op) {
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
