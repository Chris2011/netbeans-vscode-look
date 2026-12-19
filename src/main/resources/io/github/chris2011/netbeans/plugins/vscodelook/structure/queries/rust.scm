; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(mod_item name: (_) @name) @namespace
(struct_item name: (_) @name) @struct
(union_item name: (_) @name) @struct
(enum_item name: (_) @name) @enum
(enum_variant name: (_) @name) @member
(trait_item name: (_) @name) @interface
(impl_item trait: (_) @name type: (_) @returns) @class
(impl_item type: (_) @name) @class
(function_item name: (_) @name parameters: (_) @params return_type: (_)? @returns) @function
(function_signature_item name: (_) @name parameters: (_) @params return_type: (_)? @returns) @function
(field_declaration name: (_) @name type: (_) @returns) @field
(const_item name: (_) @name type: (_) @returns) @constant
(static_item name: (_) @name type: (_) @returns) @constant
(type_item name: (_) @name) @type
(macro_definition name: (_) @name) @function
