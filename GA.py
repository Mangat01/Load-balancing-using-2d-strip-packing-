from pymoo.algorithms.soo.nonconvex.ga import GA
from pymoo.problems import get_problem
from pymoo.optimize import minimize
# directly using the class
from pymoo.visualization.scatter import Scatter
plot = Scatter()

problem = get_problem("rastrigin")

algorithm = GA(
    pop_size=20
)

result = minimize(
    problem,
    algorithm,
    seed=2,
    termination=('n_gen', 10),
    verbose=False
)

print("Best Solution:", result.X)
print("Best Fitness:", result.F)