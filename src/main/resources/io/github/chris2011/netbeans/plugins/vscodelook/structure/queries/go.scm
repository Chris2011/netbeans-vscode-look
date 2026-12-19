; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(type_spec name: (_) @name type: (struct_type)) @struct
(type_spec name: (_) @name type: (interface_type)) @interface
(type_spec name: (_) @name) @type
(type_alias name: (_) @name) @type
(field_declaration name: (_) @name type: (_) @returns) @field
(method_elem name: (_) @name parameters: (_) @params result: (_)? @returns) @method
(function_declaration name: (_) @name parameters: (_) @params result: (_)? @returns) @function
(method_declaration name: (_) @name parameters: (_) @params result: (_)? @returns) @method
(source_file (const_declaration (const_spec name: (identifier) @name) @constant))
(source_file (var_declaration (var_spec name: (identifier) @name type: (_)? @returns) @variable))
