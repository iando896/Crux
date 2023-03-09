package crux.backend;

import crux.ir.*;
import crux.ir.insts.*;

import java.util.*;

/**
 * Convert the CFG into Assembly Instructions
 */
public final class CodeGen extends InstVisitor {
  private final Program p;
  private final CodePrinter out;
  private Deque<Instruction> instructionStack;
  private Map<String, Integer> varCountMap;
  private Set<Instruction> discovered;
  private Integer varCount;
  private Map<Instruction, String> currLabelMap;
  private Map<Instruction, String> currTailMap;

  private void instructionSearch(Instruction i) {
    if (i == null)
      return;
    discovered.add(i);

    instructionStack.addFirst(i);
    //Only if not in map

    if (i instanceof CopyInst) {
      String name = ((CopyInst) i).getDstVar().getName();
      if (!varCountMap.containsKey(name))
        varCountMap.put(name, ++varCount);
    } else if (i instanceof BinaryOperator) {
      String name = ((BinaryOperator) i).getDst().getName();
      if (!varCountMap.containsKey(name))
        varCountMap.put(((BinaryOperator) i).getDst().getName(), ++varCount);
    } else if (i instanceof UnaryNotInst) {
      String name = ((UnaryNotInst) i).getDst().getName();
      if (!varCountMap.containsKey(name))
        varCountMap.put(((UnaryNotInst) i).getDst().getName(), ++varCount);
    } else if (i instanceof CallInst) {
      CallInst callInst = (CallInst) i;
      for (int j = callInst.getParams().size() - 1; j >= 6; j--) {
        //System.out.println("Entering args");
        String name = callInst.getParams().get(j).getName() + "L"; //need to add to current point
        varCountMap.put(name, ++varCount);
      }
      if (callInst.getDst() != null) {
        //System.out.println("Entering ret");
        String name = callInst.getDst().getName();
        if (!varCountMap.containsKey(name))
          varCountMap.put(callInst.getDst().getName(), ++varCount);
      }
    } else if (i instanceof CompareInst) {
      String name = ((CompareInst) i).getDst().getName();
      if (!varCountMap.containsKey(name))
        varCountMap.put(name, ++varCount);
//    } else if (i instanceof ReturnInst) {
//      if (!varCountMap.containsKey(((ReturnInst) i).getReturnValue().getName()))
//        varCountMap.put(((ReturnInst) i).getReturnValue().getName(), ++varCount);
//    }
    } else if (i instanceof AddressAt) {
      String name = ((AddressAt) i).getDst().getName();
      if (!varCountMap.containsKey(name))
        varCountMap.put(((AddressAt) i).getDst().getName(), ++varCount);
    } else if (i instanceof LoadInst) {
      String name = ((LoadInst) i).getDst().getName();
      if (!varCountMap.containsKey(name))
        varCountMap.put(name, ++varCount);
    }

    for (int j = 0; j < i.numNext(); j++) {
      if (!discovered.contains(i.getNext(j)) && !(i instanceof ReturnInst))
        instructionSearch(i.getNext(j));
      else if (!(i instanceof ReturnInst) && !(i instanceof  JumpInst)) {
        currTailMap.put(i, "jmp " + currLabelMap.get(i.getNext(j)));
      }
    }

    //If no more instructions add leave
    if (i.numNext() == 0 && !(i instanceof ReturnInst)) {
      currTailMap.put(i, "leave\n    ret");
    }
  }
  public CodeGen(Program p) {
    this.p = p;
    // Do not change the file name that is outputted or it will
    // break the grader!
    instructionStack = new ArrayDeque<>();
    currTailMap = new HashMap<>();
    varCount = 0;
    out = new CodePrinter("a.s");
  }

  /**
   * It should allocate space for globals call genCode for each Function
   */
  public void genCode() {
    int[] arr = {0};
    //Set up globals
    Iterator<GlobalDecl> globalDeclIterator = p.getGlobals();
    while(globalDeclIterator.hasNext()) {
      GlobalDecl globalDecl = globalDeclIterator.next();
      out.out.printf(".comm %s, %d, 8\n", globalDecl.getSymbol().getName(), globalDecl.getNumElement().getValue() * 8);
    }

    //Function
    Iterator<Function> functionIterator = p.getFunctions();
    while(functionIterator.hasNext()) {
      //Init values
      varCount = 0;
      discovered = new HashSet<>();
      varCountMap = new HashMap<>();
      Function function = functionIterator.next();

      if(function.getName().equals("main")) {
        out.printCode(".globl main");
      }
      out.printLabel(function.getName());
      //enter with num of vars
      //create dfs of instructions and count vars and add to map/stack
      //pop stack in order and print desired code);
      currLabelMap = function.assignLabels(arr);
      for(int i = 0; i < function.getArguments().size(); i++) {
        //System.out.println("Entering args");
        varCountMap.put(function.getArguments().get(i).toString(), ++varCount);
      }

      instructionSearch(function.getStart());
      //varCount += function.getArguments().size();
      out.printCode(String.format("enter $(8 * %d), $0", (varCount % 2 == 1) ? varCount + 1 : varCount)); // keep even

      //Load params
      for(int i = 0; i < function.getArguments().size(); i++) {
        String register;
        switch (i) {
          case 0:
            register = "%rdi";
            break;
          case 1:
            register = "%rsi";
            break;
          case 2:
            register = "%rdx";
            break;
          case 3:
            register = "%rcx";
            break;
          case 4:
            register = "%r8";
            break;
          default:
            register = "%r9";
//            break;
//          default:
//            //will need to be added to the stack starting at current point of stack
//            register = String.format("%d(%%rbp)", 8 * (i - 6) + 16);
        }
        if (i > 5) {
          out.printCode(String.format("movq %d(%%rbp), %%r10", 8 * (i - 6) + 16));
          out.printCode(String.format("movq %%r10, %d(%%rbp)", -8 * varCountMap.get(function.getArguments().get(i).toString())));
        } else {
          out.printCode(String.format("movq %s, %d(%%rbp)", register, -8 * varCountMap.get(function.getArguments().get(i).toString())));
        }
      }

      //printMap(varCountMap);
      //Handle body
      while(!instructionStack.isEmpty()) {
        Instruction inst = instructionStack.getLast();
        //System.out.println(inst.toString());
        if (currLabelMap.containsKey(inst))
          out.printLabel(currLabelMap.get(inst));
        inst.accept(this);
        //Inject jumps and leave
        if (currTailMap.containsKey(inst))
          out.printCode(currTailMap.get(inst));
        instructionStack.removeLast();
      }
    }

    //System.out.println(arr[0]);
    out.close();
  }

  public void visit(AddressAt i) {
    //Have to handle arrays and global var
    //Put address into register
    LocalVar offset = i.getOffset();
    if (offset == null) { //Global var
      out.printCode(String.format("movq %s@GOTPCREL(%%rip), %%r10", i.getBase().getName()));
      out.printCode(String.format("movq %%r10, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
    } else {
      out.printCode(String.format("movq %d(%%rbp), %%r11", -8 * varCountMap.get(offset.getName())));
      out.printCode("movq $8, %r10");
      out.printCode("imul %r10, %r11");
      out.printCode(String.format("movq %s@GOTPCREL(%%rip), %%r10", i.getBase().getName()));
      out.printCode("addq %r10, %r11");
      out.printCode(String.format("movq %%r11, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
    }
    //out.printCode(String.format("movq %d(%%rbp), %r11", -8 * varCountMap.get(i.getOffset().getName())));
  }

  public void visit(BinaryOperator i) {
    switch (i.getOperator()) {
      case Add:
        out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getLeftOperand().getName()))); //Move left operand to register
        out.printCode(String.format("addq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getRightOperand().getName())));
        out.printCode(String.format("movq %%r10, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
        break;
      case Div:
        out.printCode(String.format("movq %d(%%rbp), %%rax", -8 * varCountMap.get(i.getLeftOperand().getName())));
        out.printCode("cqto");
        out.printCode(String.format("idivq %d(%%rbp)", -8 * varCountMap.get(i.getRightOperand().getName())));
        out.printCode(String.format("movq %%rax, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
        break;
      case Mul:
        //Move left operand to rax
        out.printCode(String.format("movq %d(%%rbp), %%rax", -8 * varCountMap.get(i.getLeftOperand().getName())));
        out.printCode(String.format("imulq %d(%%rbp)", -8 * varCountMap.get(i.getRightOperand().getName())));
        out.printCode(String.format("movq %%rax, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
        break;
      case Sub:
        out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getLeftOperand().getName()))); //Move left operand to register
        out.printCode(String.format("subq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getRightOperand().getName())));
        out.printCode(String.format("movq %%r10, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
    }
  }

  public void visit(CompareInst i) {
    //Load both operands to register
    //cmp registers
    //store boolean result on stack

    out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getLeftOperand().getName())));
    out.printCode(String.format("movq %d(%%rbp), %%r11", -8 * varCountMap.get(i.getRightOperand().getName())));
    out.printCode("cmp %r11, %r10");
    String set;
    switch (i.getPredicate()) {
      case EQ:
        set = "sete";
        break;
      case GE:
        set = "setge";
        break;
      case GT:
        set = "setg";
        break;
      case LE:
        set = "setle";
        break;
      case LT:
        set = "setl";
        break;
      default:
        set = "setne";
    }
    out.printCode(String.format("movq $0, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
    out.printCode(String.format("%s %d(%%rbp)", set, -8 * varCountMap.get(i.getDst().getName())));
  }

  public void visit(CopyInst i) {
    //Could be literal or temp var
    String src;
    if (i.getSrcValue() instanceof  IntegerConstant)
      src = String.format("$%d", ((IntegerConstant) i.getSrcValue()).getValue());
    else if (i.getSrcValue() instanceof BooleanConstant)
      src = String.format("$%d", (((BooleanConstant) i.getSrcValue()).getValue()) ? 1 : 0);
    else
      src = String.format("%d(%%rbp)", -8 * varCountMap.get(i.getSrcValue().toString()));

    out.printCode(String.format("movq %s, %%r10", src));
    out.printCode(String.format("movq %%r10, %d(%%rbp)", -8 * varCountMap.get(i.getDstVar().getName())));
  }

  public void visit(JumpInst i) {
    //move predicate var from stack to register
    //cmp register to 1
    //je to label
    out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getPredicate().getName())));
    out.printCode("cmp $1, %r10");
    out.printCode("je " + currLabelMap.get(i.getNext(1)));
  }

  public void visit(LoadInst i) {
    out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getSrcAddress().getName())));
    out.printCode("movq (%r10), %r11");
    out.printCode(String.format("movq %%r11, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
  }

  public void visit(StoreInst i) {
    //Get address from stack
    out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getSrcValue().getName())));
    out.printCode(String.format("movq %d(%%rbp), %%r11", -8 * varCountMap.get(i.getDestAddress().getName())));
    out.printCode("movq %r10, (%r11)");
  }

  public void visit(NopInst i) {}

  public void visit(ReturnInst i) {
    out.printCode(String.format("movq %d(%%rbp), %%rax", -8 * varCountMap.get(i.getReturnValue().getName())));
    out.printCode("leave");
    out.printCode("ret");
  }

  public void visit(CallInst i) {
    //move temp var from stack to argument register
    List<LocalVar> paramList = i.getParams();

    for (int j = 0; j < paramList.size(); j++) {

      String register;
      switch (j) {
        case 0:
          register = "%rdi";
          break;
        case 1:
          register = "%rsi";
          break;
        case 2:
          register = "%rdx";
          break;
        case 3:
          register = "%rcx";
          break;
        case 4:
          register = "%r8";
          break;
        default:
          register = "%r9";
          //will need to be added to the stack starting at current point of stack
      }
      if (j < 6) {
        out.printCode(String.format("movq %d(%%rbp), %s", -8 * varCountMap.get(paramList.get(j).toString()), register));
      } else {
        //register = String.format("%d(%%rbp)", -8 * varCountMap.get(paramList.get(j).toString())); //prior to the call
        out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(paramList.get(j).toString())));
        out.printCode(String.format("movq %%r10, %d(%%rbp)", -8 * varCountMap.get(paramList.get(j).toString() + "L")));
      }
    }
    out.printCode("call " + i.getCallee().getName());
    if (i.getDst() != null)
      out.printCode(String.format("movq %%rax, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
  }

  public void visit(UnaryNotInst i) {
    //Put inner to register
    out.printCode(String.format("movq %d(%%rbp), %%r10", -8 * varCountMap.get(i.getInner().getName()))); //passed in boolean val
    out.printCode("test %r10, %r10");
    out.printCode(String.format("movq $0, %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
    out.printCode(String.format("sete %d(%%rbp)", -8 * varCountMap.get(i.getDst().getName())));
  }

  private void printMap(Map<String, Integer> varCountMap) {
    for (String varName : varCountMap.keySet()) {
      System.out.println("key: " + varName);
      System.out.println("val: " + varCountMap.get(varName).toString());
    }
  }
}
