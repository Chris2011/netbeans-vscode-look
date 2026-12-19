; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(function_declaration name: (_) @name parameters: (_) @params) @function
(assignment_statement (variable_list name: (_) @name) (expression_list value: (function_definition parameters: (_) @params))) @function
(field name: (_) @name value: (function_definition parameters: (_) @params)) @function
