; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(function_definition type: (_)? @returns declarator: (function_declarator declarator: (_) @name parameters: (_) @params)) @function
(function_definition type: (_)? @returns declarator: (pointer_declarator declarator: (function_declarator declarator: (_) @name parameters: (_) @params))) @function
(declaration type: (_)? @returns declarator: (function_declarator declarator: (identifier) @name parameters: (_) @params)) @function
(declaration type: (_) @returns declarator: (pointer_declarator declarator: (function_declarator declarator: (identifier) @name parameters: (_) @params))) @function
(translation_unit (declaration type: (_) @returns declarator: (identifier) @name) @variable)
(translation_unit (declaration type: (_) @returns declarator: (init_declarator declarator: (identifier) @name)) @variable)
(struct_specifier name: (_) @name body: (_)) @struct
(union_specifier name: (_) @name body: (_)) @struct
(enum_specifier name: (_) @name body: (_)) @enum
(enumerator name: (_) @name) @member
(type_definition declarator: (type_identifier) @name) @type
(field_declaration type: (_) @returns declarator: (field_identifier) @name) @field
(field_declaration type: (_) @returns declarator: (pointer_declarator declarator: (field_identifier) @name)) @field
(field_declaration type: (_) @returns declarator: (array_declarator declarator: (field_identifier) @name)) @field
(preproc_def name: (_) @name) @constant
(preproc_function_def name: (_) @name parameters: (_) @params) @function
