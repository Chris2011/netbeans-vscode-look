; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(namespace_definition name: (_) @name) @namespace
(class_declaration name: (_) @name) @class
(interface_declaration name: (_) @name) @interface
(trait_declaration name: (_) @name) @class
(enum_declaration name: (_) @name) @enum
(enum_case name: (_) @name) @member
(function_definition name: (_) @name parameters: (_) @params return_type: (_)? @returns) @function
(method_declaration name: (_) @name parameters: (_) @params return_type: (_)? @returns) @method
(property_declaration type: (_)? @returns (property_element name: (_) @name)) @field
(property_promotion_parameter type: (_)? @returns name: (variable_name) @name) @field
(const_declaration (const_element (name) @name)) @constant
