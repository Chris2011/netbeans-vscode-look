; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(rule_set (selectors) @name) @rule
(mixin_statement name: (_) @name (parameters)? @params) @function
(function_statement name: (_) @name (parameters)? @params) @function
(stylesheet (declaration . (_) @name) @variable)
(media_statement) @rule
(supports_statement) @rule
(keyframes_statement (keyframes_name) @name) @rule
