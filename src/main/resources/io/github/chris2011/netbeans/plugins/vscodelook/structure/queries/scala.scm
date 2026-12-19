; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(class_definition name: (_) @name class_parameters: (_)? @params) @class
(object_definition name: (_) @name) @class
(trait_definition name: (_) @name) @interface
(enum_definition name: (_) @name) @enum
(simple_enum_case name: (_) @name) @member
(full_enum_case name: (_) @name class_parameters: (_) @params) @member
(function_definition name: (_) @name parameters: (parameters)? @params return_type: (_)? @returns) @function
(function_declaration name: (_) @name parameters: (parameters)? @params return_type: (_)? @returns) @function
(template_body (val_definition pattern: (identifier) @name type: (_)? @returns) @field)
(template_body (var_definition pattern: (identifier) @name type: (_)? @returns) @field)
