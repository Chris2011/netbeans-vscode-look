; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(class_interface . (identifier) @name) @class
(class_implementation . (identifier) @name) @class
(protocol_declaration . (identifier) @name) @interface
(method_declaration (method_type)? @returns (identifier) @name) @method
(method_definition (method_type)? @returns (identifier) @name) @method
(function_definition type: (_)? @returns declarator: (function_declarator declarator: (_) @name parameters: (_) @params)) @function
(property_declaration (struct_declaration (struct_declarator) @name)) @property
