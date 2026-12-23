package dk.ek.auction.graphql.security;

import java.util.Set;

import dk.ek.auction.graphql.config.GraphqlApiProperties;
import dk.ek.auction.graphql.error.QueryLimitExceededException;

import graphql.ExecutionResult;
import graphql.analysis.QueryTraverser;
import graphql.analysis.QueryVisitorFieldEnvironment;
import graphql.execution.ExecutionContext;
import graphql.execution.instrumentation.InstrumentationContext;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationExecuteOperationParameters;

import org.springframework.stereotype.Component;

// Beskytter mod misbrug: en forespørgsel, der er for dyb eller har for mange felter, afvises, før noget felt udføres.
// Typerne peger på hinanden i ring (Seller -> reviews -> seller -> ...), så uden en grænse kan én forespørgsel
// blive vilkårligt dyb, og med aliaser kan det samme felt hentes tusindvis af gange
@Component
public class QueryLimitInstrumentation extends SimplePerformantInstrumentation {

    // Introspektion (som GraphiQL og Postman bruger til at hente skemaet) tælles ikke med.
    // graphql-java har sin egen begrænsning af introspektion
    private static final Set<String> INTROSPECTION_ROOT_FIELDS = Set.of("__schema", "__type");

    private final int maximumQueryDepth;
    private final int maximumQueryComplexity;

    // Modtager de to grænser fra indstillingerne
    public QueryLimitInstrumentation(GraphqlApiProperties graphqlApiProperties) {
        this.maximumQueryDepth = graphqlApiProperties.maximumQueryDepth();
        this.maximumQueryComplexity = graphqlApiProperties.maximumQueryComplexity();
    }

    // Måler forespørgslen, når den er valideret mod skemaet, og stopper den, hvis den overskrider en af grænserne
    @Override
    public InstrumentationContext<ExecutionResult> beginExecuteOperation(
            InstrumentationExecuteOperationParameters parameters, InstrumentationState state) {
        QueryMeasurement queryMeasurement = measureQuery(parameters.getExecutionContext());
        if (queryMeasurement.depth() > maximumQueryDepth) {
            throw new QueryLimitExceededException("Forespørgslen er for dyb: dybden er "
                    + queryMeasurement.depth() + ", og grænsen er " + maximumQueryDepth);
        }
        if (queryMeasurement.fieldCount() > maximumQueryComplexity) {
            throw new QueryLimitExceededException("Forespørgslen er for stor: den har "
                    + queryMeasurement.fieldCount() + " felter, og grænsen er " + maximumQueryComplexity);
        }
        return super.beginExecuteOperation(parameters, state);
    }

    // Finder forespørgslens største dybde og antal felter. Fragmenter og aliaser tælles med, hver gang de bruges
    private QueryMeasurement measureQuery(ExecutionContext executionContext) {
        QueryTraverser queryTraverser = QueryTraverser.newQueryTraverser()
                .schema(executionContext.getGraphQLSchema())
                .document(executionContext.getDocument())
                .operationName(executionContext.getExecutionInput().getOperationName())
                .coercedVariables(executionContext.getCoercedVariables())
                .build();
        return queryTraverser.reducePreOrder(this::addField, new QueryMeasurement(0, 0));
    }

    // Lægger ét felt til målingen. Felter under introspektion ændrer ikke målingen
    private QueryMeasurement addField(QueryVisitorFieldEnvironment fieldEnvironment, QueryMeasurement queryMeasurement) {
        if (isIntrospectionField(fieldEnvironment)) {
            return queryMeasurement;
        }
        int depth = Math.max(queryMeasurement.depth(), calculateDepth(fieldEnvironment));
        return new QueryMeasurement(depth, queryMeasurement.fieldCount() + 1);
    }

    // Finder et felts dybde ved at tælle feltet selv og alle felterne over det. Et felt i roden har dybde 1
    private int calculateDepth(QueryVisitorFieldEnvironment fieldEnvironment) {
        int depth = 0;
        QueryVisitorFieldEnvironment currentEnvironment = fieldEnvironment;
        while (currentEnvironment != null) {
            depth++;
            currentEnvironment = currentEnvironment.getParentEnvironment();
        }
        return depth;
    }

    // Fortæller, om et felt er __schema eller __type eller ligger under et af dem
    private boolean isIntrospectionField(QueryVisitorFieldEnvironment fieldEnvironment) {
        QueryVisitorFieldEnvironment rootEnvironment = fieldEnvironment;
        while (rootEnvironment.getParentEnvironment() != null) {
            rootEnvironment = rootEnvironment.getParentEnvironment();
        }
        return INTROSPECTION_ROOT_FIELDS.contains(rootEnvironment.getField().getName());
    }

    // Resultatet af en måling: den største dybde og antallet af felter
    private record QueryMeasurement(int depth, int fieldCount) {
    }
}
