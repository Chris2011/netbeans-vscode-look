; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(class_declaration name: (_) @name) @class
(abstract_class_declaration name: (_) @name) @class
(interface_declaration name: (_) @name) @interface
(enum_declaration name: (_) @name) @enum
(enum_body name: (_) @name @member)
(enum_assignment name: (_) @name) @member
(type_alias_declaration name: (_) @name) @type
(internal_module name: (_) @name) @namespace
(module name: (_) @name) @namespace
(public_field_definition name: (_) @name value: [(arrow_function parameters: (_)? @params) (function_expression parameters: (_) @params)]) @method
(public_field_definition name: (_) @name type: (_)? @returns) @field
(property_signature name: (_) @name type: (_)? @returns) @property
(method_definition name: (_) @name parameters: (_) @params return_type: (_)? @returns) @method
(method_signature name: (_) @name parameters: (_) @params return_type: (_)? @returns) @method
(abstract_method_signature name: (_) @name parameters: (_) @params return_type: (_)? @returns) @method
(function_signature name: (_) @name parameters: (_) @params return_type: (_)? @returns) @function
(function_declaration name: (_) @name parameters: (_) @params return_type: (_)? @returns) @function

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
