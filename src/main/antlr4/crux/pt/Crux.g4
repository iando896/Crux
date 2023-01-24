grammar Crux;
program
 : declarationList EOF
 ;

designator
 : Identifier ('[' expression0 ']')?
 ;

parameter
 : type Identifier
 ;

parameterList
 : (parameter (',' parameter)*)?
 ;

//Special declaration
variableDeclaration
 : type Identifier SemiColon
 ;

arrayDeclaration
 : type Identifier '[' Integer ']' SemiColon
 ;

functionDefinition
 : type Identifier '(' parameterList ')' statementBlock
 ;

declarationList
 : declaration*
 ;

declaration
 : variableDeclaration
 | arrayDeclaration
 | functionDefinition
 ;

type
 : Identifier
 ;

literal
 : Integer
 | True
 | False
 ;

//Expressions
expression0
 : expression1 (op0 expression1)?
 ;

expression1
 : expression2
 | expression1 op1 expression2
 ;

expression2
 : expression3
 | expression2 op2 expression3
 ;

expression3
 : '!' expression3
 | '(' expression0 ')'
 | designator
 | callExpression
 | literal
 ;

callExpression
 : Identifier '(' expressionList ')'
 ;

expressionList
 : (expression0 (',' expression0)*)?
 ;

//Other important stuff
assignmentStatement
 : designator '=' expression0 SemiColon
 ;

assignmentStatementNoSemi
 : designator '=' expression0
 ;

callStatement
 : callExpression ';'
 ;

ifStatement
 : 'if' expression0 statementBlock ('else' statementBlock)?
 ;

forStatement
 : 'for' '(' assignmentStatement expression0 ';' assignmentStatementNoSemi ')' statementBlock
 ;

breakStatement
 : 'break' ';'
 ;

returnStatement
 : 'return' expression0 ';'
 ;

statement
 : variableDeclaration
 | callStatement
 | assignmentStatement
 | ifStatement
 | forStatement
 | breakStatement
 | returnStatement
 ;

statementList
 : statement*
 ;

statementBlock
 : '{' statementList '}'
 ;

//Operations
op0
 : '>=' | '<=' | '!=' | '==' | '>' | '<'
 ;

op1
 : '+' | '-' | '||'
 ;

op2
 : '*' | '/' | '&&'
 ;

//Base
SemiColon: ';';

Integer
 : '0'
 | [1-9] [0-9]*
 ;

True: 'true';
False: 'false';

Identifier
 : [a-zA-Z] [a-zA-Z0-9_]*
 ;

WhiteSpaces
 : [ \t\r\n]+ -> skip
 ;

Comment
 : '//' ~[\r\n]* -> skip
 ;



