; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(class_definition name: (_) @name) @class
(function_definition name: (_) @name parameters: (_) @params return_type: (_)? @returns) @function
(module (expression_statement (assignment left: (identifier) @name type: (_)? @returns) @variable))
(class_definition body: (block (expression_statement (assignment left: (identifier) @name type: (_)? @returns) @field)))
