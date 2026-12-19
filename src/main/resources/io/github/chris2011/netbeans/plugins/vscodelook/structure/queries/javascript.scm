; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(class_declaration name: (_) @name) @class
(field_definition property: (_) @name value: [(arrow_function parameters: (_)? @params) (function_expression parameters: (_) @params)]) @method
(field_definition property: (_) @name) @field

(method_definition name: (_) @name parameters: (_) @params) @method
(function_declaration name: (_) @name parameters: (_) @params) @function
(generator_function_declaration name: (_) @name parameters: (_) @params) @function
(variable_declarator name: (identifier) @name value: [(arrow_function parameters: (_)? @params) (function_expression parameters: (_) @params)]) @function
(variable_declarator name: (identifier) @name value: (class)) @class
(assignment_expression left: (member_expression property: (_) @name) right: [(arrow_function parameters: (_)? @params) (function_expression parameters: (_) @params)]) @function
(pair key: (_) @name value: [(arrow_function parameters: (_)? @params) (function_expression parameters: (_) @params)]) @method
(program (lexical_declaration (variable_declarator name: (identifier) @name) @variable))
(program (variable_declaration (variable_declarator name: (identifier) @name) @variable))
(program (export_statement declaration: (lexical_declaration (variable_declarator name: (identifier) @name) @variable)))
